package com.naturalist.insects;

import java.util.Optional;
import com.naturalist.observability.Level;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.data.FileName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;

/**
 * Adds a photograph to a catalog entry at any Linnaean rank (order, family,
 * genus, or species), optionally recording a {@link OrganismObservation} when a
 * naturalist is signed in. Resolves the observation's {@link GridCell} area from the claimed cell
 * or the upload's EXIF fix, strips the upload's metadata, stores what is left through the
 * {@link ImageStore}, then
 * builds a {@link PhotoAddition} aggregate and delegates to an
 * {@link InsectAddPhotoTransaction} so the image and observation are persisted
 * atomically; if the addition is refused or persistence fails the stored file is deleted.
 */
@DomainService
class InsectPhotoCommandImpl implements InsectCommand.PhotoCommand {

    /** The image-store space holding insect photos. */
    public static final String SPACE = "insects";

    private static final Observer observer = Observer.forClass(InsectPhotoCommandImpl.class);
    private final ImageStore imageStore;
    private final InsectAddPhotoTransaction transaction;
    private final InsectSubjects subjects;

    InsectPhotoCommandImpl(ImageStore imageStore, InsectAddPhotoTransaction transaction, InsectSubjects subjects) {
        Objects.requireNonNull(imageStore, "imageStore");
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(subjects, "subjects");
        this.imageStore = imageStore;
        this.transaction = transaction;
        this.subjects = subjects;
    }

    @Override
    public void add(InsectRankName subject, ImageUpload upload,
                    @Nullable NaturalistName naturalist,
                    @Nullable String notes, @Nullable String location, @Nullable GridCell area) {
        MethodObserver methodObserver = observer.forMethod("add");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .valueObject(upload, "upload")
                .entityNameOrNull(naturalist, "naturalist")
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes")
                .valueObjectOrNull(area, "area"))
                .throwWhenInvalid();

        Optional<? extends NamedEntity<?>> found = subjects.find(subject);
        // an uncatalogued subject is refused, counted, before anything is written: the caller answers "no such insect"
        InvariantObservation subjectCheck = methodObserver.state(s -> s
                .isPresent(found, "subjectExists"))
                .observe(Level.WARN);
        if (subjectCheck.isNotValid()) {
            throw new UnknownSubjectException(subjectCheck.scope(), subjectCheck.violations());
        }

        // The EXIF is read for the cell, then gone: nothing downstream sees the camera's metadata.
        // A strip can leave an upload that was not really an image with no image at all.
        GridCell observedArea = GridCell.resolve(area, upload);
        ImageUpload stripped = upload.withoutMetadata();
        methodObserver.state(s -> s.valueObject(stripped, "strippedUpload")).throwWhenInvalid();

        FileName stored = imageStore.store(SPACE, stripped);

        OrganismObservation<InsectObservationId, InsectRankName> observation = null;
        InsectObservationId observationId = null;
        if (naturalist != null) {
            observationId = InsectObservationId.create();
            observation = new OrganismObservation<>(
                    observationId, naturalist, subject, Instant.now(),
                    StringUtils.defaultIfBlank(notes, null),
                    StringUtils.defaultIfBlank(location, null),
                    observedArea,
                    null);
        }

        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = new OrganismImage<>(
                InsectImageId.create(), subject, Instant.now(), stored, observationId);
        PhotoAddition photoAddition = new PhotoAddition(image, observation);
        try {
            methodObserver.state(pa -> pa.aggregate(photoAddition, "photoAddition"))
                    .throwWhenInvalid();
        } catch (InvariantViolationException refused) {
            // Already counted by the state check: only undo the store, do not notice it again.
            throw discardStored(methodObserver, stored, refused);
        }

        try {
            transaction.execute(photoAddition);
        } catch (RuntimeException e) {
            methodObserver.noticeError("transactionExecute", e, Handling.RETHROWN);
            throw discardStored(methodObserver, stored, e);
        }
    }

    /**
     * Deletes the stored file after {@code cause} refused or failed the addition; returns {@code cause} to
     * rethrow. A failed delete leaves the file on disk, so it is counted before it rides along as suppressed.
     */
    private <E extends RuntimeException> E discardStored(MethodObserver methodObserver, FileName stored, E cause) {
        try {
            imageStore.delete(SPACE, stored);
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            cause.addSuppressed(deleteFailure);
        }
        return cause;
    }
}
