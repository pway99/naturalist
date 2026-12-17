package com.naturalist.ecology.console;

import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.PendingIdentification;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The sentences the journal shows about identifying from a photo: the notice that a request was submitted, the
 * refusals at submit, and how a settled request (not kept, or failed) is worded on {@code /journal} and on its own
 * page. The refusal and budget sentences are the identify page's own words ({@code identification-console}'s
 * {@code identify.jte}), repeated here because this console cannot depend on that one: change them together.
 */
final class JournalIdentifyWords {

    /** The refusal of an identify row from a naturalist without VISION. */
    static final String NEEDS_VISION = "Identifying from a photo needs identification access.";

    /** What {@code /journal} says once a request was submitted. */
    static final String SUBMITTED =
            "Submitted. Your photo is being identified — check back in a minute; it will appear in your journal.";

    /** The refusal of a submit while the naturalist already has as many requests waiting as they may. */
    static final String TOO_MANY_WAITING = "You have 3 identifications in progress — check back when one finishes.";

    private static final Observer observer = Observer.forClass(JournalIdentifyWords.class);

    /** The budget's per-naturalist limit kind, as a budget refusal's detail names it. */
    private static final String PER_USER = "PER_USER";
    /** What a not-kept answer calls an organism the model gave no name for. */
    private static final String UNNAMED = "this organism";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);

    private JournalIdentifyWords() {
    }

    /**
     * The notice a form shows when the per-client rate limit sent the viewer back with {@code ?limit=RATE}, worded as the
     * identify page words it; none shows no notice, and any other value (a hand-edited or stale link) is counted under
     * the caller's {@code methodObserver} at INFO and shows no notice.
     */
    static List<String> limitNotice(MethodObserver methodObserver, @Nullable String limit) {
        methodObserver.arguments(i -> i
                .isTrue(limit == null || "RATE".equals(limit), "limit"))
                .observe(Level.INFO);
        return "RATE".equals(limit)
                ? List.of("Too many identification requests right now. Please wait a moment and try again.")
                : List.of();
    }

    /** A waiting request's line on {@code /journal} and its page. */
    static String waiting(String target) {
        observer.arguments("waiting", i -> i.notNull(target, "target")).throwWhenInvalid();
        return "Identifying '" + target + "' — check back soon";
    }

    /** A settled request's line on {@code /journal}: the target, and in a few words why nothing was recorded. */
    static String settledLine(PendingIdentification request) {
        observer.arguments("settledLine", i -> i
                .notNull(request, "request")
                .whenNotNull(request, c -> c
                        .notNull(request.target(), "target")
                        .isTrue(request.answer() != null || request.failure() != null, "settled"))).throwWhenInvalid();
        if (request.answer() != null) {
            return request.target() + ": " + notKeptInWords(request.answer());
        }
        return request.target() + ": could not be identified (" + failureInWords(request.failure()) + ")";
    }

    /** Why an answer was not kept, in a few words, by the pipeline's reason name. */
    static String notKeptInWords(PendingIdentification.Answer notKept) {
        observer.arguments("notKeptInWords", i -> i.valueObject(notKept, "notKept")).throwWhenInvalid();
        return switch (notKept.reason()) {
            case "NOT_FOUND" -> "not found";
            case "TOO_MANY" -> "too much in the photo";
            case "NO_RECEIVER" -> "not kept on this site yet";
            case PendingIdentification.REVEALS_ADDRESS -> "the photo shows an address";
            case "UNPLACEABLE" -> "could not be placed";
            default -> "not kept";
        };
    }

    /** Why a request failed, in a few words. */
    static String failureInWords(PendingIdentification.Failure failure) {
        observer.arguments("failureInWords", i -> i.valueObject(failure, "failure")).throwWhenInvalid();
        return switch (failure.reason()) {
            case TIMED_OUT -> "it took too long";
            case VENDOR_ERROR -> "the identifier did not answer";
            case BUDGET_EXHAUSTED -> PER_USER.equals(failure.limit()) ? "your daily limit was reached"
                    : "high demand";
            case PHOTO_UNUSABLE -> "the photo could not be read";
            case NOT_RECORDABLE -> "the sighting could not be recorded";
        };
    }

    /** The request page's sentence for a reply that was not kept, by the pipeline's reason name. */
    static String notKept(PendingIdentification.Answer notKept, String target) {
        observer.arguments("notKept", i -> i
                .valueObject(notKept, "notKept")
                .notNull(target, "target")).throwWhenInvalid();
        return switch (notKept.reason()) {
            case PendingIdentification.REVEALS_ADDRESS -> "Your photo shows " + (notKept.addressSeen() == null
                    ? "an address" : notKept.addressSeen()) + ". We don't keep photos that could show where someone "
                    + "lives. Crop it out or take a closer photo, then try again.";
            case "NO_RECEIVER" -> "The Backyard Naturalist can't keep " + named(notKept) + " yet.";
            case "NOT_FOUND" -> "We couldn't find " + target + " in this photo.";
            case "TOO_MANY" -> "Too much in this photo to pick one organism: get closer to the one you mean.";
            case "UNPLACEABLE" -> "The answer for " + target + " could not be placed in a part of the tree of life "
                    + "this site keeps, so nothing was kept.";
            default -> "The identification of " + target + " was not kept.";
        };
    }

    /** The request page's sentence for a failed request. */
    static String failure(PendingIdentification.Failure failure) {
        observer.arguments("failure", i -> i.valueObject(failure, "failure")).throwWhenInvalid();
        return switch (failure.reason()) {
            case TIMED_OUT -> "The identifier took too long to answer. Try again.";
            case VENDOR_ERROR -> "The identifier could not answer. Please try again later.";
            case BUDGET_EXHAUSTED -> PER_USER.equals(failure.limit())
                    ? "You've reached your daily identification limit. It resets " + resets(failure.resetAt())
                    + " -- try again then."
                    : "Identification is temporarily unavailable due to high demand. Please try again later.";
            case PHOTO_UNUSABLE -> "The identifier could not read this photo. Try again with another photo.";
            case NOT_RECORDABLE -> "The answer could not be recorded: the zone, the sub-zone or the sighting it was "
                    + "for has changed or is gone. Try again to identify it afresh.";
        };
    }

    /** The model's reply for the request page, or null when it gave nothing to show. */
    static JournalViews.@Nullable ModelAnswer answer(PendingIdentification.Answer notKept) {
        observer.arguments("answer", i -> i.valueObject(notKept, "notKept")).throwWhenInvalid();
        if (notKept.commonName() == null && notKept.scientificName() == null && notKept.modelNote() == null
                && notKept.evidence() == null) {
            return null;
        }
        return new JournalViews.ModelAnswer(notKept.commonName(), notKept.scientificName(), notKept.modelNote(),
                notKept.evidence());
    }

    private static String resets(@Nullable Instant resetAt) {
        return resetAt == null ? "tomorrow" : "on " + WHEN.format(resetAt.atZone(JournalSettings.GARDEN));
    }

    private static String named(PendingIdentification.Answer notKept) {
        if (notKept.commonName() != null && !notKept.commonName().isBlank()) {
            return notKept.commonName();
        }
        return notKept.scientificName() == null ? UNNAMED : notKept.scientificName();
    }
}
