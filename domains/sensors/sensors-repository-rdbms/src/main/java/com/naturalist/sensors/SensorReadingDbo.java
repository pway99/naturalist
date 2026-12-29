package com.naturalist.sensors;

import com.naturalist.ddd.NamedValues;
import com.naturalist.measurements.ElectricalConductivity;
import com.naturalist.measurements.MoisturePercent;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link SensorReading} — a surrogate-UUID {@code Entity}: the {@link SensorReadingId}'s
 * UUID is the primary key. The sensor is a real foreign key on {@code sensor(id)}, carried here by name and
 * resolved in SQL. {@code zoneId} and {@code subZoneName} are soft cross-domain references into zone (no FK),
 * stored on the reading so a window of readings is found by zone and time alone.
 */
@DboSchema(table = "sensor_reading", primaryKey = "id",
        foreignKeys = @Fk(columns = "sensor_id", references = "sensor(id)"),
        entity = SensorReading.class)
final class SensorReadingDbo implements Dbo {
    String id;                     // the SensorReadingId's UUID as text; mapper casts it (::uuid)
    String sensorName;             // JOIN-derived from sensor_id on read; resolved to the id on write
    String zoneId;                 // the ZoneId's UUID as text; the mapper casts it (::uuid)
    String subZoneName;            // nullable
    Instant recordedAt;
    Integer adValue;
    BigDecimal moisturePercent;
    BigDecimal ecDsPerMeter;       // nullable
    BigDecimal temperatureCelsius; // nullable
    String notes;                  // nullable

    private static final Observer observer = Observer.forClass(SensorReadingDbo.class);

    static SensorReadingDbo from(SensorReading reading) {
        observer.arguments("from", i -> i
                .namedEntity(reading, "reading"))
                .throwWhenInvalid();
        SensorReadingDbo d = new SensorReadingDbo();
        d.id = NamedValues.value(reading.id()).toString();
        d.sensorName = NamedValues.value(reading.sensorName());
        d.zoneId = NamedValues.value(reading.zone()).toString();
        d.subZoneName = reading.subZoneName() == null ? null : NamedValues.value(reading.subZoneName());
        d.recordedAt = reading.recordedAt();
        d.adValue = reading.adValue();
        d.moisturePercent = NamedValues.value(reading.moisturePercent());
        d.ecDsPerMeter = reading.ecDsPerMeter() == null ? null : NamedValues.value(reading.ecDsPerMeter());
        d.temperatureCelsius = NamedValues.value(reading.temperatureCelsius());
        d.notes = reading.notes();
        return d;
    }

    SensorReading toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new SensorReading(
                NamedValues.read(SensorReadingId.class, id),
                SensorName.of(sensorName),
                NamedValues.read(ZoneId.class, zoneId),
                subZoneName == null ? null : SubZoneName.of(subZoneName),
                recordedAt,
                adValue,
                MoisturePercent.of(moisturePercent),
                ecDsPerMeter == null ? null : ElectricalConductivity.of(ecDsPerMeter),
                temperatureCelsius == null ? null : TemperatureCelsius.of(temperatureCelsius),
                notes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(SensorReadingId.class, id) != null, "id")
                .kebabFormat(sensorName, "sensorName")
                .maxLength(sensorName, 64, "sensorName")
                .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId")
                .whenNotNull(subZoneName, n -> n.kebabFormat(subZoneName, "subZoneName"))
                .maxLength(subZoneName, 64, "subZoneName")
                .notNull(recordedAt, "recordedAt")
                .notNull(adValue, "adValue")
                .notNull(moisturePercent, "moisturePercent");
    }
}
