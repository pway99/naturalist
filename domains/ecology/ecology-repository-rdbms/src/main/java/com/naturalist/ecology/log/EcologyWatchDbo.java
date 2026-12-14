package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.WatchId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link Watch}: the parent row only; what was found is a child table
 * ({@link EcologyWatchFoundDbo}) the adapter loads in one batched select. The target is a {@link Participant}
 * stored flat (its subject as domain / rank / name, no FK, rebuilt through the {@link ParticipantRefCodec}),
 * the duration as whole seconds.
 */
@DboSchema(table = "watch", primaryKey = "id", entity = Watch.class)
final class EcologyWatchDbo implements Dbo {
    String id;               // the WatchId's UUID as text; the mapper casts it (::uuid)
    String observedBy;       // naturalist slug (cross-domain, no FK)
    String targetDomain;
    String targetRank;
    String targetName;
    Integer targetCount;     // nullable
    String targetStage;      // nullable
    Instant startedOn;
    Long durationSeconds;
    String zoneName;         // nullable
    String subZoneName;      // nullable
    Integer areaLat;         // nullable pair with areaLon
    Integer areaLon;
    String notes;            // nullable

    private static final Observer observer = Observer.forClass(EcologyWatchDbo.class);

    static EcologyWatchDbo from(Watch watch, ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .namedEntity(watch, "watch")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologyWatchDbo d = new EcologyWatchDbo();
        d.id = NamedValues.value(watch.id()).toString();
        d.observedBy = NamedValues.value(watch.observedBy());
        EntityRef subject = watch.target().subject();
        d.targetDomain = subject.domain().value();
        d.targetRank = codec.rankOf(subject);
        d.targetName = NamedValues.value(subject.name());
        d.targetCount = watch.target().count();
        d.targetStage = watch.target().stage();
        d.startedOn = watch.startedOn();
        d.durationSeconds = watch.duration().toSeconds();
        d.zoneName = watch.zone() == null ? null : NamedValues.value(watch.zone());
        d.subZoneName = watch.subZone() == null ? null : NamedValues.value(watch.subZone());
        GridCell area = watch.area();
        if (area != null) {
            d.areaLat = area.latIndex();
            d.areaLon = area.lonIndex();
        }
        d.notes = watch.notes();
        return d;
    }

    Watch toEntity(List<Watch.Found> found, ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(found, "found")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // a target the codec cannot resolve reads as null: the watch is invalid and its consumer decides
        return new Watch(
                NamedValues.read(WatchId.class, id),
                NaturalistName.of(observedBy),
                new Participant(codec.resolve(targetDomain, targetRank, targetName), targetCount, targetStage),
                startedOn,
                durationSeconds == null ? null : Duration.ofSeconds(durationSeconds),
                found,
                zoneName == null ? null : ZoneName.of(zoneName),
                subZoneName == null ? null : SubZoneName.of(subZoneName),
                areaLat == null || areaLon == null ? null : GridCell.of(areaLat, areaLon),
                notes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(WatchId.class, id) != null, "id")
                .kebabFormat(observedBy, "observedBy")
                .maxLength(observedBy, NaturalistName.MAX_LENGTH, "observedBy")
                .notBlank(targetDomain, "targetDomain")
                .maxLength(targetDomain, 64, "targetDomain")
                .notBlank(targetRank, "targetRank")
                .maxLength(targetRank, 32, "targetRank")
                .notBlank(targetName, "targetName")
                .maxLength(targetName, 128, "targetName")
                .atLeastOrNull(targetCount, 1, "targetCount")
                .whenNotNull(targetStage, s -> s.maxLength(targetStage, Participant.MAX_STAGE_LENGTH, "targetStage"))
                .notNull(startedOn, "startedOn")
                .notNull(durationSeconds, "durationSeconds")
                .whenNotNull(zoneName, z -> z
                        .kebabFormat(zoneName, "zoneName")
                        .maxLength(zoneName, 64, "zoneName"))
                .whenNotNull(subZoneName, z -> z
                        .kebabFormat(subZoneName, "subZoneName")
                        .maxLength(subZoneName, 64, "subZoneName"))
                .isTrue((areaLat == null) == (areaLon == null), "areaLatAndLonTogether");
    }
}
