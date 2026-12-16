package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Composition-root seam through which an approved shared photo reaches the organism domain that keeps its subject.
 * Each organism domain has one, answering for its own {@link #domain()}; the review queue picks the receiver whose
 * domain is the share's subject's. The photo itself is not copied: the receiving domain records the same
 * {@link PhotoId}.
 *
 * <p>A correction that moves a shared photo to another organism shares it with the new subject's receiver, then
 * {@link #withdraw}s it from the old one's; the sighting page offers a participant's {@link #ancestors} first when it is
 * corrected.
 *
 * <p>The organism domains do not read ecology: the app implements this port by calling each domain's own photo
 * command, and converts the {@link EntityRef} to that domain's rank name there.
 */
public interface SharedPhotoReceiver {

    /** The organism domain this receiver writes to. */
    DomainId domain();

    /**
     * Records {@code photo} on {@code subject}'s page as {@code naturalist}'s observation on {@code observedOn}.
     *
     * @throws com.naturalist.exception.InvariantViolationException when {@code subject} belongs to another domain,
     *         or the domain's catalogue holds no such rank; nothing is written
     */
    void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn);

    /**
     * Takes {@code photo} off {@code subject}'s page: the image of that rank that references it goes, and the
     * observation the share recorded for it, unless another image still references that observation. The photo itself
     * stays stored. Idempotent: nothing to remove (never shared there, or withdrawn already) returns quietly, counted
     * at INFO by the domain, so a retried correction finishes.
     *
     * @throws com.naturalist.exception.InvariantViolationException when {@code subject} belongs to another domain;
     *         nothing is removed
     */
    void withdraw(EntityRef subject, PhotoId photo);

    /**
     * The catalogued ancestors of each of {@code subjects} that belongs to this domain, nearest first (a species' genus,
     * family and order; a genus' family and order; a family's order), as far as the catalogue lists them: a rank whose
     * parent the catalogue does not hold offers none above it. A subject of another domain, or one the catalogue does not
     * hold, is absent from the answer. One batched read per rank level, never one per subject.
     */
    Map<EntityRef, List<EntityRef>> ancestors(Set<EntityRef> subjects);
}
