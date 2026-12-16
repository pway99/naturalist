package com.naturalist.photos;

import com.naturalist.data.FileName;
import com.naturalist.ddd.Entity;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * One stored photo: the one file every page that shows it refers to by its {@link PhotoId}, under {@code file} in the
 * {@value PhotoSettings#IMAGE_SPACE} image space. {@code owner} is the naturalist who took it; only a public catalogue
 * photo may have none. A {@link Visibility#PRIVATE} photo is seen by its owner alone, a {@link Visibility#PUBLIC} one
 * by anyone.
 */
public record Photo(
        PhotoId id,
        @Nullable NaturalistName owner,
        Instant addedOn,
        FileName file,
        Visibility visibility
) implements Entity<PhotoId> {

    /**
     * True when the photo is public, or private and {@code viewer} is its owner. {@code viewer} is null for someone not
     * signed in, who sees public photos only. A private photo with no owner is seen by no one.
     */
    public boolean visibleTo(@Nullable NaturalistName viewer) {
        return visibility == Visibility.PUBLIC || owner != null && owner.equals(viewer);
    }

    /** The same photo, seen by anyone. */
    public Photo published() {
        return withVisibility(Visibility.PUBLIC);
    }

    /** The same photo, seen by {@code changed}: an ownerless photo made private breaks {@code ownedOrPublic}. */
    public Photo withVisibility(Visibility changed) {
        return new Photo(id, owner, addedOn, file, changed);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityNameOrNull(owner, "owner")
                .notNull(addedOn, "addedOn")
                .namedValue(file, "file")
                .notNull(visibility, "visibility")
                .isTrue(owner != null || visibility == Visibility.PUBLIC, "ownedOrPublic");
    }
}
