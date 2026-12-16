package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;

import java.time.Instant;

/**
 * Composition-root seam through which an approved shared photo reaches the organism domain that keeps its subject.
 * Each organism domain has one, answering for its own {@link #domain()}; the review queue picks the receiver whose
 * domain is the share's subject's. The photo itself is not copied: the receiving domain records the same
 * {@link PhotoId}.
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
}
