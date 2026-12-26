package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;

/** Use-case command: moving a catalogue photo (one no naturalist owns) to the organism it really shows. */
public interface RankPhotoCommand {

    /**
     * Moves {@code photo} from the rank {@code from} to {@code to}, keeping the same {@link PhotoId} and date added.
     *
     * <p>Who may move it: an admin, or the naturalist the photo's observation names, who is the one that added it; a
     * photo with no observation can be moved only by an admin. A photo with an owner never moves here.
     *
     * <p>The photo is kept on the target before it is removed from the old rank, so a failure between the two leaves
     * it on both, never on neither, and the same call again finishes the move. On that retry the photo is already on
     * the target, so the details given first stand and new ones are ignored; a retry with a different target leaves the
     * photo on both targets.
     *
     * <p>A photo already gone from {@code from} and present on the target is a move already made: the old rank is
     * cleared of any trace of it and the target is returned. Then nothing is cited again and {@code seenAs} is not
     * called.
     *
     * <p>An {@link RankPhotoTarget.Page} whose rank the catalogue lacks is created, needing no VISION and charged to
     * nobody's budget. Its links are cited. A refused move creates no rank and cites nothing, with one exception: a
     * page not known to be catalogued that lands on {@code from} itself is refused as {@code SAME_RANK} only after its
     * catalogue write and its citations. The photo stays where it is.
     *
     * <p>{@code seenAs} says how the moved photo was seen. It is called at most once, with the photo as it is on the
     * old rank, after {@code mover} is allowed to move it and before a rank is created or anything is written, so the
     * caller needs no read of its own. It answers null exactly when the photo has no observation; the observer stays
     * the same.
     *
     * @return the rank the photo is now on
     * @throws RankPhotoRefused      {@code NOT_FOUND}, {@code SAME_RANK}, {@code NOT_CATALOGUED},
     *                               {@code DAY_MISSING} when {@code seenAs} answers null for a photo with an
     *                               observation, or {@code DAY_TO_COME} when it answers a day to come
     * @throws IdentificationRefused {@code UNKNOWN_PAGE}, {@code RANK_NOT_IDENTIFIABLE} or {@code NO_RECEIVER}, for an
     *                               EOL page
     * @throws com.naturalist.exception.InvariantViolationException when {@code seenAs} answers something for a
     *                                                              photo without an observation, or a value that is
     *                                                              not valid; or when a
     *                                                              receiver refuses the page
     */
    EntityRef reidentify(RankPhotoMover mover, EntityRef from, PhotoId photo, RankPhotoTarget to,
                         Function<RankPhoto, @Nullable SightedAs> seenAs);
}
