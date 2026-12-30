package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link StakeoutInfo}, the root of a stakeout; its finds are rows of their own
 * ({@link EcologyStakeoutFindDbo}). A watched organism is a {@link Participant} stored flat (its subject as domain /
 * rank / name, no FK, rebuilt through the {@link ParticipantRefCodec}); a watched zone has no target columns, only its
 * {@code zone_id}. The duration is whole seconds.
 */
@DboSchema(table = "stakeout", primaryKey = "id", entity = StakeoutInfo.class)
final class EcologyStakeoutInfoDbo implements Dbo {
    String id;               // the StakeoutId's UUID as text; the mapper casts it (::uuid)
    String observedBy;       // naturalist slug (cross-domain, no FK)
    String targetDomain;     // nullable group: the three are null together for a zone
    String targetRank;
    String targetName;
    Integer targetCount;     // nullable
    String targetStage;      // nullable
    Instant startedOn;
    Long durationSeconds;
    String zoneId;         // nullable; the ZoneId's UUID as text; the mapper casts it (::uuid)
    String subZoneName;      // nullable
    Integer areaLat;         // nullable pair with areaLon
    Integer areaLon;
    String notes;            // nullable

    private static final Observer observer = Observer.forClass(EcologyStakeoutInfoDbo.class);

    static EcologyStakeoutInfoDbo from(StakeoutInfo stakeout, ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .namedEntity(stakeout, "stakeout")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologyStakeoutInfoDbo d = new EcologyStakeoutInfoDbo();
        d.id = NamedValues.value(stakeout.id()).toString();
        d.observedBy = NamedValues.value(stakeout.observedBy());
        switch (stakeout.target()) {
            case StakeoutTarget.OfOrganism organism -> {
                Participant watched = organism.participant();
                d.targetDomain = watched.subject().domain().value();
                d.targetRank = codec.rankOf(watched.subject());
                d.targetName = NamedValues.value(watched.subject().name());
                d.targetCount = watched.count();
                d.targetStage = watched.stage();
            }
            // the zone is zone_id, below: the target columns stay null
            case StakeoutTarget.OfZone zone -> {
            }
        }
        d.startedOn = stakeout.startedOn();
        d.durationSeconds = stakeout.duration().toSeconds();
        d.zoneId = stakeout.zone() == null ? null : NamedValues.value(stakeout.zone()).toString();
        d.subZoneName = stakeout.subZone() == null ? null : NamedValues.value(stakeout.subZone());
        GridCell area = stakeout.area();
        if (area != null) {
            d.areaLat = area.latIndex();
            d.areaLon = area.lonIndex();
        }
        d.notes = stakeout.notes();
        return d;
    }

    StakeoutInfo toEntity(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // a target the codec cannot resolve reads as null: the stakeout is invalid and its consumer decides
        StakeoutTarget target = targetDomain == null
                ? new StakeoutTarget.OfZone()
                : new StakeoutTarget.OfOrganism(new Participant(
                codec.resolve(targetDomain, targetRank, targetName), targetCount, targetStage));
        return new StakeoutInfo(
                NamedValues.read(StakeoutId.class, id),
                NaturalistName.of(observedBy),
                target,
                startedOn,
                durationSeconds == null ? null : Duration.ofSeconds(durationSeconds),
                zoneId == null ? null : NamedValues.read(ZoneId.class, zoneId),
                subZoneName == null ? null : SubZoneName.of(subZoneName),
                areaLat == null || areaLon == null ? null : GridCell.of(areaLat, areaLon),
                notes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(StakeoutId.class, id) != null, "id")
                .kebabFormat(observedBy, "observedBy")
                .maxLength(observedBy, NaturalistName.MAX_LENGTH, "observedBy")
                .isTrue(targetOrZone(), "targetOrZone")
                .whenNotNull(targetDomain, t -> t
                        .notBlank(targetDomain, "targetDomain")
                        .maxLength(targetDomain, 64, "targetDomain"))
                .whenNotNull(targetRank, t -> t
                        .notBlank(targetRank, "targetRank")
                        .maxLength(targetRank, 32, "targetRank"))
                .whenNotNull(targetName, t -> t
                        .notBlank(targetName, "targetName")
                        .maxLength(targetName, 128, "targetName"))
                .atLeastOrNull(targetCount, 1, "targetCount")
                .whenNotNull(targetStage, s -> s.maxLength(targetStage, Participant.MAX_STAGE_LENGTH, "targetStage"))
                .notNull(startedOn, "startedOn")
                .notNull(durationSeconds, "durationSeconds")
                .whenNotNull(zoneId, z -> z
                        .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId"))
                .whenNotNull(subZoneName, z -> z
                        .kebabFormat(subZoneName, "subZoneName")
                        .maxLength(subZoneName, 64, "subZoneName"))
                .isTrue((areaLat == null) == (areaLon == null), "areaLatAndLonTogether");
    }

    /** The table's {@code stakeout_target_or_zone}: a whole target, or no part of one and a zone. */
    private boolean targetOrZone() {
        if (targetDomain != null) {
            return targetRank != null && targetName != null;
        }
        return targetRank == null && targetName == null && targetCount == null && targetStage == null && zoneId != null;
    }
}
