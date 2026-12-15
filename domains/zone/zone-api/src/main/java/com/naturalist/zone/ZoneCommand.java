package com.naturalist.zone;

import com.naturalist.naturalist.NaturalistName;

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
}
