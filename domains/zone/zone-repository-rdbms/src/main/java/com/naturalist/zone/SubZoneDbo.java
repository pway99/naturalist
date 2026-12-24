package com.naturalist.zone;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.soil.SoilProfileName;
import com.naturalist.zone.subzone.PestPressureRecord;
import com.naturalist.zone.subzone.RelativePosition;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import com.naturalist.zone.subzone.ThripsHabitatRisk;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link SubZone} — a slug-identified {@code NamedEntity} owned by a zone: the
 * parent zone is a real foreign key on {@code zone_info(id)}, carried here by the zone's UUID ({@code zone_info.zone_id}) and resolved in SQL. {@code soilProfileName} is a nullable soft
 * reference into the soil domain (no FK). The pest-pressure history is a value-object list that never
 * outlives or is read apart from its sub-zone, so it travels as one JSON array in a text column; each record
 * is held as plain strings so a stored value the domain no longer knows is handed on (as a null component for
 * the consumer's invariants to judge) rather than thrown here.
 */
@DboSchema(table = "sub_zone", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "parent_zone_id", references = "zone_info(id)"),
        entity = SubZone.class)
final class SubZoneDbo implements Dbo {
    Long id;                      // numeric identity anchor; never surfaces in the domain
    String name;
    String parentZone;           // the parent ZoneId's UUID as text: JOIN-derived from parent_zone_id on read; resolved to the id on write
    String position;
    BigDecimal areaSqft;
    String surfaceHabitatRisk;
    String soilProfileName;       // nullable
    String pestPressureHistory;   // JSON array, '[]' when empty

    private static final Observer observer = Observer.forClass(SubZoneDbo.class);

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final TypeReference<List<PestRow>> PEST_ROWS = new TypeReference<>() {
    };

    /** One {@link PestPressureRecord} as stored: enums by name, dates as ISO text. */
    private record PestRow(String pathogen, String severity, String detectedDate, String resolvedDate, Integer season,
                           String notes) {
    }

    static SubZoneDbo from(SubZone subZone) {
        observer.arguments("from", i -> i
                .namedEntity(subZone, "subZone"))
                .throwWhenInvalid();
        SubZoneDbo d = new SubZoneDbo();
        d.name = NamedValues.value(subZone.name());
        d.parentZone = NamedValues.value(subZone.parentZone()).toString();
        d.position = subZone.position().name();
        d.areaSqft = NamedValues.value(subZone.areaSqft());
        d.surfaceHabitatRisk = subZone.surfaceHabitatRisk().name();
        d.soilProfileName = subZone.soilProfileName() == null ? null : NamedValues.value(subZone.soilProfileName());
        d.pestPressureHistory = write(subZone.pestPressureHistory());
        return d;
    }

    SubZone toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new SubZone(
                SubZoneName.of(name),
                NamedValues.read(ZoneId.class, parentZone),
                Enums.named(RelativePosition.class, position),
                AreaSquareFeet.of(areaSqft),
                Enums.named(ThripsHabitatRisk.class, surfaceHabitatRisk),
                soilProfileName == null ? null : SoilProfileName.of(soilProfileName),
                read(pestPressureHistory));
    }

    private static String write(List<PestPressureRecord> history) {
        List<PestRow> rows = history.stream()
                .map(r -> new PestRow(r.pathogen().name(), r.severity().name(), r.detectedDate().toString(),
                        r.resolvedDate() == null ? null : r.resolvedDate().toString(), r.season(), r.notes()))
                .toList();
        try {
            return JSON.writeValueAsString(rows);
        } catch (JsonProcessingException e) {
            observer.noticeError("write", "jsonSerializePestPressureHistory", e, Handling.WRAPPED);
            throw new IllegalStateException("Cannot store the pest pressure history", e);
        }
    }

    private static List<PestPressureRecord> read(String json) {
        try {
            return JSON.readValue(json, PEST_ROWS).stream()
                    .map(r -> new PestPressureRecord(
                            Enums.named(PestPressureRecord.Pathogen.class, r.pathogen()),
                            Enums.named(PestPressureRecord.PestSeverity.class, r.severity()),
                            dateOrNull(r.detectedDate()),
                            dateOrNull(r.resolvedDate()),
                            r.season(),
                            r.notes()))
                    .toList();
        } catch (JsonProcessingException | RuntimeException e) {
            observer.noticeError("read", "jsonParsePestPressureHistory", e, Handling.WRAPPED);
            throw new IllegalStateException("Cannot read the stored pest pressure history", e);
        }
    }

    /**
     * A stored date as given, or null for text that is not an ISO date: the record's own invariants judge
     * the missing value (J4), as {@link Enums#named} does for the enum fields.
     */
    private static LocalDate dateOrNull(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException unreadable) {
            observer.refused("dateOrNull", "isoDate").observe(Level.WARN);
            return null;
        }
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .isTrue(NamedValues.read(ZoneId.class, parentZone) != null, "parentZone")
                .notBlank(position, "position")
                .enumValue(position, RelativePosition.class, "position")
                .maxLength(position, 16, "position")
                .notNull(areaSqft, "areaSqft")
                .notBlank(surfaceHabitatRisk, "surfaceHabitatRisk")
                .enumValue(surfaceHabitatRisk, ThripsHabitatRisk.class, "surfaceHabitatRisk")
                .maxLength(surfaceHabitatRisk, 16, "surfaceHabitatRisk")
                .whenNotNull(soilProfileName, n -> n.kebabFormat(soilProfileName, "soilProfileName"))
                .maxLength(soilProfileName, 64, "soilProfileName")
                .notBlank(pestPressureHistory, "pestPressureHistory");
    }
}
