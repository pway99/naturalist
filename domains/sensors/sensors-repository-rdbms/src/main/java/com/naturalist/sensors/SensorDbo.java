package com.naturalist.sensors;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.measurements.DepthInches;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link Sensor} — a slug-identified {@code NamedEntity}; the slug is the unique natural
 * key and the numeric {@code id} is the FK anchor {@code sensor_reading} points at. {@code zoneId} and
 * {@code subZoneName} are soft cross-domain references into zone (no FK).
 */
@DboSchema(table = "sensor", primaryKey = "id", unique = {"name"}, entity = Sensor.class)
final class SensorDbo implements Dbo {
    Long id;                       // numeric identity anchor (BIGINT IDENTITY); never surfaces in the domain
    String name;
    String model;
    String zoneId;                 // the ZoneId's UUID as text; the mapper casts it (::uuid)
    String subZoneName;            // nullable
    BigDecimal depthInches;
    LocalDate installedDate;
    LocalDate lastRelocatedDate;   // nullable
    Boolean customCalibrationMode;
    Integer adValueAtZeroMoisture; // nullable
    Integer adValueAtSaturation;   // nullable
    String notes;                  // nullable

    private static final Observer observer = Observer.forClass(SensorDbo.class);

    static SensorDbo from(Sensor sensor) {
        observer.arguments("from", i -> i
                .namedEntity(sensor, "sensor"))
                .throwWhenInvalid();
        SensorDbo d = new SensorDbo();
        d.name = NamedValues.value(sensor.name());
        d.model = sensor.model().name();
        d.zoneId = NamedValues.value(sensor.zone()).toString();
        d.subZoneName = sensor.subZoneName() == null ? null : NamedValues.value(sensor.subZoneName());
        d.depthInches = NamedValues.value(sensor.depthInches());
        d.installedDate = sensor.installedDate();
        d.lastRelocatedDate = sensor.lastRelocatedDate();
        d.customCalibrationMode = sensor.customCalibrationMode();
        d.adValueAtZeroMoisture = sensor.adValueAtZeroMoisture();
        d.adValueAtSaturation = sensor.adValueAtSaturation();
        d.notes = sensor.notes();
        return d;
    }

    Sensor toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new Sensor(
                SensorName.of(name),
                Enums.named(Sensor.SensorModel.class, model),
                NamedValues.read(ZoneId.class, zoneId),
                subZoneName == null ? null : SubZoneName.of(subZoneName),
                DepthInches.of(depthInches),
                installedDate,
                lastRelocatedDate,
                customCalibrationMode != null && customCalibrationMode,
                adValueAtZeroMoisture,
                adValueAtSaturation,
                notes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .notBlank(model, "model")
                .enumValue(model, Sensor.SensorModel.class, "model")
                .maxLength(model, 16, "model")
                .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId")
                .whenNotNull(subZoneName, n -> n.kebabFormat(subZoneName, "subZoneName"))
                .maxLength(subZoneName, 64, "subZoneName")
                .notNull(depthInches, "depthInches")
                .notNull(installedDate, "installedDate")
                .notNull(customCalibrationMode, "customCalibrationMode");
    }
}
