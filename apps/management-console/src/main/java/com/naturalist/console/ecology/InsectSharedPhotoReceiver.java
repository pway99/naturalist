package com.naturalist.console.ecology;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.insects.InsectCommand;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectsDomain;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

/**
 * The insects domain's {@link SharedPhotoReceiver}: the bridge from an approved journal photo to
 * {@link InsectCommand.PhotoCommand#share}, so insects never reads ecology. It turns the share's {@link EntityRef} into the
 * {@link InsectRankName} it carries and refuses, counted, a reference from another domain or one naming no insects rank;
 * the command checks the rest and writes.
 */
@Component
class InsectSharedPhotoReceiver implements SharedPhotoReceiver {

    private static final Observer observer = Observer.forClass(InsectSharedPhotoReceiver.class);
    private static final InsectsDomain INSECTS = new InsectsDomain();

    private final InsectCommand insectCommand;

    InsectSharedPhotoReceiver(InsectCommand insectCommand) {
        this.insectCommand = Objects.requireNonNull(insectCommand, "insectCommand");
    }

    @Override
    public DomainId domain() {
        return INSECTS;
    }

    @Override
    public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        observer.arguments("share", i -> i
                .valueObject(subject, "subject")
                .isTrue(isInsects(subject), "insectDomain")
                .isTrue(namesInsectRank(subject), "insectRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        insectCommand.photos().share((InsectRankName) subject.name(), photo, naturalist, observedOn);
    }

    /** Whether {@code subject} belongs to insects; a null subject or domain does not. */
    private static boolean isInsects(EntityRef subject) {
        return subject != null && subject.domain() != null && INSECTS.value().equals(subject.domain().value());
    }

    /** Whether {@code subject} names an insects rank; a null subject or name does not. */
    private static boolean namesInsectRank(EntityRef subject) {
        return subject != null && subject.name() instanceof InsectRankName;
    }
}
