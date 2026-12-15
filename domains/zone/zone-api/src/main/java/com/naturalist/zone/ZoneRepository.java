package com.naturalist.zone;

import com.naturalist.data.EntityRepository;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * Namespace for the zone bounded context's repositories (ADR-020): the catalogue of zones and their
 * sub-zones. A {@code class}, so the nested contracts stay {@code protected}; cross-domain access goes
 * through the public {@link ZoneQuery}.
 *
 * <ul>
 *   <li>{@link InfoRepository} — {@link ZoneInfo} entities.</li>
 *   <li>{@link SubZoneRepository} — {@link SubZone} entities.</li>
 *   <li>{@link PhotoRepository} — {@link ZonePhoto} entities.</li>
 * </ul>
 */
class ZoneRepository {

    private ZoneRepository() {
    }

    protected interface InfoRepository extends EntityRepository<ZoneId, ZoneInfo> {

        /** Every zone. Input-bounded: a garden has a handful of zones. */
        List<ZoneInfo> getAll();

        /**
         * The zones the naturalist owns or that are shared with everyone, by name. Not input-bounded: it grows with
         * every zone any naturalist shares with everyone. Unpaged until the paging contract reaches it (parked).
         */
        List<ZoneInfo> getVisibleTo(NaturalistName naturalist);

        /** The owner's zone with this name in any case, or null when the owner has none: a name is unique per owner, whatever its case. */
        @Nullable
        ZoneInfo findByOwnerAndName(NaturalistName owner, ZoneName name);
    }

    protected interface SubZoneRepository extends EntityRepository<SubZoneName, SubZone> {

        /** The sub-zones of any of the given zones, in one read. */
        List<SubZone> getByZones(Set<ZoneId> zones);
    }

    protected interface PhotoRepository extends EntityRepository<ZonePhotoId, ZonePhoto> {

        /**
         * The zone's photos, newest {@code takenOn} first, then newest {@code dateAdded}, in one read. Input-bounded
         * by the one zone.
         */
        List<ZonePhoto> getByZone(ZoneId zone);

        /** Removes the photo row; an unknown id is a no-op. */
        void delete(ZonePhotoId id);
    }
}
