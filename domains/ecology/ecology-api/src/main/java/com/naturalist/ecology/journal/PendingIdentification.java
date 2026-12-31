package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.ddd.Entity;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A request to identify one photo, submitted by a naturalist and settled later by a background worker: everything the
 * journal form said when it was submitted, frozen, so the worker records the sighting from it exactly as the form
 * would have. {@code WAITING} until the worker has an answer; then the row is deleted when the answer is kept and the
 * sighting recorded, or becomes {@code NOT_KEPT} (the model's {@link Answer}) or {@code FAILED} (a {@link Failure} the
 * page can word). Owned by {@code naturalist}: the journal is private to its owner.
 *
 * @param searched    the participants the form already named, besides the one being identified
 * @param interactions the form's interactions
 * @param target      what the identify row asked about, in the naturalist's words
 * @param count       the identified participant's count, if given
 * @param stage       the identified participant's life stage, if given
 * @param location    where on the subject the model should look, if the form said
 * @param correcting  the sighting this request corrects, or null when it records a new one
 * @param photo       the stored photo in the image store, or null once it was deleted because it revealed an address
 * @param submittedAt when the naturalist submitted it
 * @param attemptedAt when a worker last claimed it; null until one has
 * @param answer      the model's answer, present exactly when the request is {@code NOT_KEPT}
 * @param failure     why it failed, present exactly when the request is {@code FAILED}
 */
public record PendingIdentification(
        PendingIdentificationId id,
        NaturalistName naturalist,
        List<Participant> searched,
        List<Interaction> interactions,
        Instant observedOn,
        @Nullable ZoneId zone,
        @Nullable SubZoneName subZone,
        @Nullable GridCell area,
        @Nullable String notes,
        String target,
        @Nullable Integer count,
        @Nullable String stage,
        @Nullable String location,
        @Nullable SightingId correcting,
        @Nullable FileName photo,
        Status status,
        Instant submittedAt,
        @Nullable Instant attemptedAt,
        @Nullable Answer answer,
        @Nullable Failure failure
) implements Entity<PendingIdentificationId> {

    /** The pipeline's own name for an answer whose photo showed an address; its photo is deleted at once. */
    public static final String REVEALS_ADDRESS = "REVEALS_ADDRESS";

    private static final Observer observer = Observer.forClass(PendingIdentification.class);

    /** Where a request stands. */
    public enum Status {
        /** Submitted, and either waiting for a worker or being worked. */
        WAITING,
        /** The model answered, and the answer was not kept; the page shows it. */
        NOT_KEPT,
        /** No answer came, or a kept one could not be recorded. */
        FAILED
    }

    /**
     * The model's answer when it was not kept: nothing was recorded, and the request page shows these words.
     *
     * @param reason         why the identification was not kept, by the identification pipeline's own name
     *                       ({@code NOT_FOUND}, {@code TOO_MANY}, {@code NO_RECEIVER}, {@code REVEALS_ADDRESS})
     * @param scientificName the deepest name the model proposed, if it proposed one
     * @param commonName     the model's common name, if it gave one
     * @param modelNote      the model's own words when it did not identify the target, if any
     * @param addressSeen    the address the model saw, when that is why
     * @param evidence       what the model saw that led to its answer, if it gave an answer
     * @param eolLineage     EOL's lineage for the placed answer, root first, or null when EOL placed nothing
     */
    public record Answer(String reason, @Nullable ScientificName scientificName, @Nullable String commonName,
                         @Nullable String modelNote, @Nullable String addressSeen, @Nullable String evidence,
                         @Nullable List<String> eolLineage) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(reason, "reason")
                    .namedValueOrNull(scientificName, "scientificName")
                    .whenNotNull(eolLineage, c -> c.noNullElements(eolLineage, "eolLineage"));
        }
    }

    /**
     * Why a request failed.
     *
     * @param reason  the cause
     * @param limit   for {@code BUDGET_EXHAUSTED}, the name of the limit that was reached
     * @param resetAt for {@code BUDGET_EXHAUSTED}, when the limit lets the naturalist try again
     */
    public record Failure(Reason reason, @Nullable String limit, @Nullable Instant resetAt) implements ValueObject {

        /** The causes a page can word. */
        public enum Reason {
            TIMED_OUT, VENDOR_ERROR, BUDGET_EXHAUSTED, PHOTO_UNUSABLE, NOT_RECORDABLE
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notNull(reason, "reason")
                    .whenNotNull(limit, c -> c.notBlank(limit, "limit"))
                    .isTrue((limit == null && resetAt == null) || reason == Reason.BUDGET_EXHAUSTED,
                            "limitOnlyForBudgetExhausted");
        }
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(naturalist, "naturalist")
                .noNullElements(searched, "searched")
                .valueObjectCollection(searched, "searched")
                .noNullElements(interactions, "interactions")
                .valueObjectCollection(interactions, "interactions")
                .notNull(observedOn, "observedOn")
                .entityIdOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .valueObjectOrNull(area, "area")
                .whenNotNull(notes, c -> c.maxLength(notes, Sighting.MAX_NOTES_LENGTH, "notes"))
                .notBlank(target, "target")
                .whenNotNull(target, c -> c.maxLength(target, IdentifyRow.MAX_TARGET_LENGTH, "target"))
                .atLeastOrNull(count, 1, "countPositive")
                .whenNotNull(stage, c -> c
                        .notBlank(stage, "stage")
                        .maxLength(stage, Participant.MAX_STAGE_LENGTH, "stage"))
                .entityIdOrNull(correcting, "correcting")
                .namedValueOrNull(photo, "photo")
                .notNull(status, "status")
                .notNull(submittedAt, "submittedAt")
                .valueObjectOrNull(answer, "answer")
                .valueObjectOrNull(failure, "failure")
                .isTrue(searchedDistinct(), "searchedDistinct")
                .isTrue(subZone == null || zone != null, "subZoneHasZone")
                .isTrue((answer != null) == (status == Status.NOT_KEPT), "answerIffNotKept")
                .isTrue((failure != null) == (status == Status.FAILED), "failureIffFailed")
                .isTrue(photo != null || revealedAnAddress(), "photoPresent");
    }

    private boolean searchedDistinct() {
        if (searched == null) {
            return true;
        }
        Set<EntityRef> seen = new HashSet<>();
        for (Participant participant : searched) {
            if (participant != null && !seen.add(participant.subject())) {
                return false;
            }
        }
        return true;
    }

    /** The photo is deleted, and the request keeps no photo, only when the model saw an address in it. */
    private boolean revealedAnAddress() {
        return answer != null && REVEALS_ADDRESS.equals(answer.reason());
    }

    /** True while a worker may still pick it up. */
    public boolean waiting() {
        return status == Status.WAITING;
    }

    /** True when a worker may claim it: waiting, and unclaimed or last claimed strictly before {@code staleBefore}. */
    public boolean isClaimableAt(Instant staleBefore) {
        observer.arguments("isClaimableAt", i -> i.notNull(staleBefore, "staleBefore")).throwWhenInvalid();
        return waiting() && (attemptedAt == null || attemptedAt.isBefore(staleBefore));
    }

    /** This request, settled as not kept with the model's answer. */
    public PendingIdentification asNotKept(Answer answer) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, Status.NOT_KEPT, submittedAt, attemptedAt,
                answer, null);
    }

    /** This request, settled as failed for the reason. */
    public PendingIdentification asFailed(Failure failure) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, Status.FAILED, submittedAt, attemptedAt,
                null, failure);
    }

    public PendingIdentification withSearched(List<Participant> searched) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withZone(@Nullable ZoneId zone) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withSubZone(@Nullable SubZoneName subZone) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withNotes(@Nullable String notes) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withTarget(String target) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withCount(@Nullable Integer count) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withPhoto(@Nullable FileName photo) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withStatus(Status status) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withAttemptedAt(@Nullable Instant attemptedAt) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withAnswer(@Nullable Answer answer) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }

    public PendingIdentification withFailure(@Nullable Failure failure) {
        return new PendingIdentification(id, naturalist, searched, interactions, observedOn, zone, subZone, area,
                notes, target, count, stage, location, correcting, photo, status, submittedAt, attemptedAt, answer,
                failure);
    }
}
