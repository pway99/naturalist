package com.naturalist.identification;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.photos.Photo;
import org.jspecify.annotations.Nullable;

/**
 * Who may move a rank photo: the one rule {@link RankPhotoCommandImpl} enforces and {@link RankPhotoQueryImpl}
 * answers. Only a catalogue photo moves, by an admin or by the naturalist who added it.
 */
final class RankPhotoPermission {

    private static final Observer observer = Observer.forClass(RankPhotoPermission.class);

    private RankPhotoPermission() {
    }

    /** True when no naturalist owns the photo. An owned one is a journal photo, moved by correcting its sighting. */
    static boolean isCataloguePhoto(Photo photo) {
        observer.arguments("isCataloguePhoto", i -> i
                .namedEntity(photo, "photo"))
                .throwWhenInvalid();
        return photo.owner() == null;
    }

    /**
     * True when {@code mover} may move {@code photo}.
     *
     * @param addedBy the naturalist the photo's observation names, or null when it has no observation: then only an
     *                admin may move it
     */
    static boolean allows(RankPhotoMover mover, Photo photo, @Nullable NaturalistName addedBy) {
        observer.arguments("allows", i -> i
                .valueObject(mover, "mover")
                .namedEntity(photo, "photo")
                .entityNameOrNull(addedBy, "addedBy"))
                .throwWhenInvalid();
        return isCataloguePhoto(photo) && (mover.admin() || addedBy != null && addedBy.equals(mover.naturalist()));
    }
}
