package com.naturalist.zone;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;

import java.time.LocalDate;
import java.util.List;

/**
 * The zone bounded context's write port: a naturalist adds a zone and changes the ones they own. A name is unique
 * per owner. A zone that does not exist and a zone another naturalist owns are refused alike.
 */
public interface ZoneCommand {

    /**
     * Adds a zone the owner holds, {@link ZoneSharing#PRIVATE} until they share it.
     *
     * @throws ZoneNameTakenException when the owner already has a zone with that name
     */
    ZoneId add(NaturalistName owner, ZoneName name, ZoneType type);

    /**
     * Gives the zone a new name; the same name it has is a no-op.
     *
     * @throws NotZoneOwnerException    when the zone is missing or not the owner's
     * @throws ZoneNameTakenException  when the owner already has another zone with that name
     */
    void rename(NaturalistName owner, ZoneId zone, ZoneName name);

    /** @throws NotZoneOwnerException when the zone is missing or not the owner's */
    void changeType(NaturalistName owner, ZoneId zone, ZoneType type);

    /**
     * Shares the zone, and its gallery photos with it: {@link ZoneSharing#EVERYONE} publishes every photo of the
     * gallery, {@link ZoneSharing#PRIVATE} makes them private again. Going private, the photos change first and a
     * failure is rethrown with the zone still shared; going public, a failure after the zone is shared is counted, not
     * thrown. Sharing again sets the photos again.
     *
     * @throws NotZoneOwnerException when the zone is missing or not the owner's
     */
    void share(NaturalistName owner, ZoneId zone, ZoneSharing sharing);

    /** The zone's photo gallery, which only the zone's owner changes. */
    PhotoCommand photos();

    interface PhotoCommand {

        /**
         * Stores each upload once in the photo store (metadata stripped, owned by the owner, public while the zone is
         * shared with everyone) and adds it to the owner's zone as a photo taken on {@code takenOn}, reading the zone
         * once. An upload the store refuses, or cannot take because its write cap is full, or whose store or row
         * insert fails, is skipped (counted where it happens) and the rest still go in.
         *
         * @return the ids of the photos stored, in upload order
         * @throws NotZoneOwnerException when the zone is missing or not the owner's; nothing is stored
         */
        List<ZonePhotoId> addAll(NaturalistName owner, ZoneId zone, LocalDate takenOn, List<ImageUpload> uploads);

        /**
         * Removes the photo row, then releases the photo from the photo store.
         *
         * @throws NotZoneOwnerException when the zone is missing or not the owner's, or the photo is missing or is
         *                               not the zone's
         */
        void remove(NaturalistName owner, ZoneId zone, ZonePhotoId photo);
    }
}
