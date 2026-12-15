package com.naturalist.zone;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.zone.subzone.SubZone;

import java.util.Collection;
import java.util.List;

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
