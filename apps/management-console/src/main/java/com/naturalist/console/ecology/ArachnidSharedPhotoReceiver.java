package com.naturalist.console.ecology;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.arachnids.ArachnidCommand;
import com.naturalist.arachnids.ArachnidRankName;
import com.naturalist.arachnids.ArachnidsDomain;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

/**
 * The arachnids domain's {@link SharedPhotoReceiver}: the bridge from an approved journal photo to
 * {@link ArachnidCommand.PhotoCommand#share}, so arachnids never reads ecology. It turns the share's {@link EntityRef} into the
 * {@link ArachnidRankName} it carries and refuses, counted, a reference from another domain or one naming no arachnids rank;
 * the command checks the rest and writes.
 */
@Component
class ArachnidSharedPhotoReceiver implements SharedPhotoReceiver {

    private static final Observer observer = Observer.forClass(ArachnidSharedPhotoReceiver.class);
    private static final ArachnidsDomain ARACHNIDS = new ArachnidsDomain();

    private final ArachnidCommand arachnidCommand;

    ArachnidSharedPhotoReceiver(ArachnidCommand arachnidCommand) {
        this.arachnidCommand = Objects.requireNonNull(arachnidCommand, "arachnidCommand");
    }

    @Override
    public DomainId domain() {
        return ARACHNIDS;
    }

    @Override
    public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        observer.arguments("share", i -> i
                .valueObject(subject, "subject")
                .isTrue(isArachnids(subject), "arachnidDomain")
                .isTrue(namesArachnidRank(subject), "arachnidRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        arachnidCommand.photos().share((ArachnidRankName) subject.name(), photo, naturalist, observedOn);
    }

    /** Whether {@code subject} belongs to arachnids; a null subject or domain does not. */
    private static boolean isArachnids(EntityRef subject) {
        return subject != null && subject.domain() != null && ARACHNIDS.value().equals(subject.domain().value());
    }

    /** Whether {@code subject} names an arachnids rank; a null subject or name does not. */
    private static boolean namesArachnidRank(EntityRef subject) {
        return subject != null && subject.name() instanceof ArachnidRankName;
    }
}
