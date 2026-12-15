package com.naturalist.zone;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;

import java.time.LocalDate;
import java.util.List;

/**
 * The zone bounded context's write port: a naturalist adds a zone and changes the ones they own. A title is unique
 * per owner. A zone that does not exist and a zone another naturalist owns are refused alike.
 */
public interface ZoneCommand {

    /**
     * Adds a zone the owner holds, {@link ZoneSharing#PRIVATE} until they share it.
     *
     * @throws ZoneTitleTakenException when the owner already has a zone with that title
     */
    ZoneId add(NaturalistName owner, ZoneName title, ZoneType type);

    /**
     * Gives the zone a new title; the same title it has is a no-op.
     *
     * @throws NotZoneOwnerException    when the zone is missing or not the owner's
     * @throws ZoneTitleTakenException  when the owner already has another zone with that title
     */
    void rename(NaturalistName owner, ZoneId zone, ZoneName title);

    /** @throws NotZoneOwnerException when the zone is missing or not the owner's */
    void changeType(NaturalistName owner, ZoneId zone, ZoneType type);

    /** @throws NotZoneOwnerException when the zone is missing or not the owner's */
    void share(NaturalistName owner, ZoneId zone, ZoneSharing sharing);

    /** The zone's photo gallery, which only the zone's owner changes. */
    PhotoCommand photos();

    interface PhotoCommand {

        /**
         * Stores each upload (metadata stripped, in the {@value ZoneSettings#IMAGE_SPACE} image space) and adds it to the
         * owner's zone as a photo taken on {@code takenOn}, reading the zone once. An upload the store refuses, or
         * cannot take because its write cap is full, is skipped (counted where it happens) and the rest still go in.
         *
         * @return the ids of the photos stored, in upload order
         * @throws NotZoneOwnerException when the zone is missing or not the owner's; nothing is stored
         */
        List<ZonePhotoId> addAll(NaturalistName owner, ZoneId zone, LocalDate takenOn, List<ImageUpload> uploads);

        /**
         * Removes the photo row, then its stored file.
         *
         * @throws NotZoneOwnerException when the zone is missing or not the owner's, or the photo is missing or is
         *                               not the zone's
         */
        void remove(NaturalistName owner, ZoneId zone, ZonePhotoId photo);
    }
}
