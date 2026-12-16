package com.naturalist.photos;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * The photos domain's write port: stores one photo once, makes it public, and lets it go. It checks no owner: the
 * domain that holds the {@link PhotoId} (the journal, a zone) decides who may do what with it.
 */
public interface PhotoCommand {

    /**
     * Strips the upload's metadata, stores it (with its tile) in the {@value PhotoSettings#IMAGE_SPACE} image space,
     * then writes the row. If the row is refused or its insert fails, the stored file is deleted and the failure
     * rethrown. {@code owner} may be null only for a {@link Visibility#PUBLIC} catalogue photo.
     *
     * @return the new photo's id
     * @throws com.naturalist.observation.ImageRefusedException when the store refuses the upload; nothing is stored
     */
    PhotoId store(@Nullable NaturalistName owner, ImageUpload upload, Visibility visibility);

    /** Makes the photo public; an already public photo is left as it is. A missing photo is refused. */
    void publish(PhotoId id);

    /**
     * Sets every photo of {@code ids} to {@code visibility}, from one read: a zone's gallery when its sharing changes.
     * A photo already so is left; a missing one is skipped (counted at INFO), and so is one the change would break,
     * an ownerless catalogue photo made private (counted at WARN). A failed row update is rethrown, so the caller
     * decides; the photos before it are already changed. Input-bounded by the ids: the photos of one zone.
     */
    void setVisibility(Set<PhotoId> ids, Visibility visibility);

    /**
     * Deletes the photo row, then its file. The caller says when nothing refers to it any more: there is no reference
     * counting. A missing photo is a no-op.
     */
    void release(PhotoId id);

    /**
     * Releases every photo of {@code ids} as {@link #release} does, from one read: every row, then every file. A missing
     * photo is skipped (counted); a failed file delete is counted and the rest are still deleted. Input-bounded by
     * the ids: the photos of one sighting.
     */
    void releaseAll(Set<PhotoId> ids);
}
