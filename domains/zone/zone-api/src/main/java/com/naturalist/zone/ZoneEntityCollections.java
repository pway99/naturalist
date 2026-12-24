package com.naturalist.zone;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.zone.subzone.PestPressureRecord;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Namespace for the zone bounded context's {@link BehavioralCollection} return types (ADR-011).
 *
 * <ul>
 *   <li>{@link ZoneInfoCollection} — multi-result return type for {@link ZoneInfo}.</li>
 *   <li>{@link SubZoneCollection} — multi-result return type for {@link SubZone}.</li>
 *   <li>{@link ZonePhotoCollection} — multi-result return type for {@link ZonePhoto}.</li>
 * </ul>
 */
public interface ZoneEntityCollections {

    final class ZoneInfoCollection extends BehavioralCollection<ZoneInfo> {

        ZoneInfoCollection(Collection<ZoneInfo> zones) {
            super(zones);
        }

        public static ZoneInfoCollection of(Collection<ZoneInfo> zones) {
            return new ZoneInfoCollection(zones);
        }

        public static ZoneInfoCollection empty() {
            return new ZoneInfoCollection(List.of());
        }
    }

    /**
     * A zone's sub-zones, and the multi-result return type for {@link SubZone}. Null sub-zones are left out when it
     * is built (counted by the base constructor), so every method here reads only sub-zones that are present. A
     * nameless sub-zone is kept and matches no name; the zone's {@code invariants()} report it.
     */
    final class SubZoneCollection extends BehavioralCollection<SubZone> {

        SubZoneCollection(Collection<SubZone> subZones) {
            super(subZones);
        }

        public static SubZoneCollection of(Collection<SubZone> subZones) {
            return new SubZoneCollection(subZones);
        }

        public static SubZoneCollection empty() {
            return new SubZoneCollection(List.of());
        }

        /**
         * The sub-zone with this name. A missing or malformed name points at a mistake upstream: it is counted at
         * {@code WARN} and answers empty.
         */
        public Optional<SubZone> findByName(SubZoneName subZoneName) {
            if (observer().arguments("findByName", i -> i
                    .entityName(subZoneName, "subZoneName"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return Optional.empty();
            }
            return stream()
                    .filter(s -> s.matchesName(subZoneName))
                    .findFirst();
        }

        /** Whether any sub-zone has documented TSWV pressure in any season. */
        public boolean hasTswvHistory() {
            return stream().anyMatch(SubZone::hasTswvHistory);
        }

        /**
         * Whether any sub-zone has unresolved pest pressure in the given season. A missing season has nothing to
         * read: it is counted at {@code WARN} and answers {@code false}.
         */
        public boolean hasActivePressure(Integer season) {
            return observer().arguments("hasActivePressure", i -> i
                    .notNull(season, "season"))
                    .observe(Level.WARN)
                    .whenValid(() -> stream().anyMatch(s -> s.hasActivePressure(season)))
                    .otherwise(() -> false);
        }

        /**
         * These sub-zones with {@code updated} in place of the one of the same name, or added when none has it. An
         * invalid {@code updated} is kept, for the consumer to observe; a missing one is counted at {@code WARN} and
         * this collection is returned unchanged. A nameless sub-zone replaces none.
         */
        public SubZoneCollection withReplaced(SubZone updated) {
            if (observer().arguments("withReplaced", i -> i
                    .notNull(updated, "updated"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return this;
            }
            Predicate<SubZone> sameName = s -> updated.name() != null && s.matchesName(updated.name());
            boolean replaced = stream().anyMatch(sameName);
            return new SubZoneCollection(replaced
                    ? stream().map(s -> sameName.test(s) ? updated : s).toList()
                    : Stream.concat(stream(), Stream.of(updated)).toList());
        }

        /**
         * These sub-zones with {@code record} appended to the history of the one stored under this name. An invalid
         * record is kept and a malformed name still finds its sub-zone, for the consumer to observe. A missing argument,
         * or a name no sub-zone has, is counted at {@code WARN} and this collection is returned unchanged.
         */
        public SubZoneCollection withPestPressureRecord(SubZoneName subZoneName, PestPressureRecord record) {
            MethodObserver methodObserver = observer().forMethod("withPestPressureRecord");
            if (methodObserver.arguments(i -> i
                    .notNull(subZoneName, "subZoneName")
                    .notNull(record, "record"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return this;
            }
            Optional<SubZone> found = stream()
                    .filter(s -> s.matchesName(subZoneName))
                    .findFirst();
            return methodObserver.state(s -> s
                    .isPresent(found, "subZoneFound"))
                    .observe(Level.WARN)
                    .whenValid(() -> withReplaced(found.get().withAddedPestPressureRecord(record)))
                    .otherwise(() -> this);
        }
    }

    final class ZonePhotoCollection extends BehavioralCollection<ZonePhoto> {

        ZonePhotoCollection(Collection<ZonePhoto> photos) {
            super(photos);
        }

        public static ZonePhotoCollection of(Collection<ZonePhoto> photos) {
            return new ZonePhotoCollection(photos);
        }

        public static ZonePhotoCollection empty() {
            return new ZonePhotoCollection(List.of());
        }
    }
}
