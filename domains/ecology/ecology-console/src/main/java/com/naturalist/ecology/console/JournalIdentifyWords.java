package com.naturalist.ecology.console;

import com.naturalist.ecology.journal.IdentifiedSighting;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * The sentences the sighting form shows when an identify row's identification was refused or not kept. They are the
 * identify page's own words ({@code identification-console}'s {@code identify.jte} and {@code not-kept.jte}),
 * repeated here because this console cannot depend on that one: change them together.
 */
final class JournalIdentifyWords {

    /** The refusal of an identify row from a naturalist without VISION. */
    static final String NEEDS_VISION = "Identifying from a photo needs identification access.";

    /** What every not-kept answer adds: the save wrote nothing, and the identification was spent. */
    static final String NOTHING_SAVED = "Nothing was saved, and this identification counts toward your allowance. "
            + "Search for the organism instead, or choose a photo again.";

    private static final Observer observer = Observer.forClass(JournalIdentifyWords.class);

    /** The budget's per-naturalist limit kind, as a budget refusal's detail names it. */
    private static final String PER_USER = "PER_USER";
    /** What a not-kept answer calls an organism the model gave no name for. */
    private static final String UNNAMED = "this organism";

    private JournalIdentifyWords() {
    }

    /** Whether the refusal came after the model answered, so the identification is spent and the row searches. */
    static boolean spent(IdentificationRefused refused) {
        observer.arguments("spent", i -> i
                .notNull(refused, "refused")
                .whenNotNull(refused, c -> c.notNull(refused.reason(), "reason"))).throwWhenInvalid();
        return refused.reason() == IdentificationRefused.Reason.UNPLACEABLE;
    }

    /** The sentence for a refused identification of {@code target}. */
    static String refusal(IdentificationRefused refused, String target) {
        observer.arguments("refusal", i -> i
                .notNull(refused, "refused")
                .whenNotNull(refused, c -> c.notNull(refused.reason(), "reason"))
                .notNull(target, "target")).throwWhenInvalid();
        return refusal(refused.reason(), refused.detail(), target);
    }

    /**
     * The sentence for a refusal for {@code reason}, with the refusal's {@code detail} when it has one: a budget's
     * limit kind, or the rank EOL gives a page that is not one the catalogue identifies to. A correction to an EOL page
     * is refused for the same reasons; {@code target} is used only by {@code UNPLACEABLE}, which a correction never
     * raises.
     */
    static String refusal(IdentificationRefused.Reason reason, @Nullable String detail, String target) {
        observer.arguments("refusal", i -> i
                .notNull(reason, "reason")
                .notNull(target, "target")).throwWhenInvalid();
        return switch (reason) {
            case RATE_LIMITED -> "Too many identification requests right now. Please wait a moment and try again.";
            case BUDGET_EXHAUSTED -> PER_USER.equals(detail)
                    ? "You've reached your daily identification limit. It resets tomorrow -- try again then."
                    : "Identification is temporarily unavailable due to high demand. Please try again later.";
            case BUSY -> "Two identifications are already running. Please wait a few seconds and try again.";
            case UNPLACEABLE -> "The answer for " + target + " could not be placed in a part of the tree of life this "
                    + "site keeps, so nothing was kept.";
            case UNKNOWN_PAGE -> "That EOL page is not in the tree of life this site has imported, so nothing was "
                    + "changed.";
            case RANK_NOT_IDENTIFIABLE -> detail == null || detail.isBlank()
                    ? "The EOL page must be an order, family, genus or species, so nothing was changed."
                    : "That EOL page is " + withArticle(detail) + ", not an order, family, genus or species, so "
                    + "nothing was changed.";
            case NO_RECEIVER -> "EOL places that page outside the insects, arachnids and plants this site keeps, so "
                    + "nothing was changed.";
            case NEEDS_VISION -> "Adding a new organism to the catalogue needs identification access, which this "
                    + "account does not have, so nothing was changed.";
        };
    }

    /** {@code noun} after "a", or "an" when it starts with a vowel: "an infraorder", "a class". */
    private static String withArticle(String noun) {
        String lower = noun.toLowerCase(Locale.ROOT);
        boolean vowel = !lower.isEmpty() && "aeiou".indexOf(lower.charAt(0)) >= 0;
        return (vowel ? "an " : "a ") + lower;
    }

    /** The sentence for a reply that was not kept, by the pipeline's reason name. */
    static String notKept(IdentifiedSighting.NotKept notKept, String target) {
        observer.arguments("notKept", i -> i
                .valueObject(notKept, "notKept")
                .notNull(target, "target")).throwWhenInvalid();
        return switch (notKept.reason()) {
            case "REVEALS_ADDRESS" -> "Your photo shows " + (notKept.addressSeen() == null ? "an address"
                    : notKept.addressSeen()) + ". We don't keep photos that could show where someone lives. Crop it "
                    + "out or take a closer photo, then try again.";
            case "NO_RECEIVER" -> "The Backyard Naturalist can't keep " + named(notKept) + " yet.";
            case "NOT_FOUND" -> "We couldn't find " + target + " in this photo.";
            case "TOO_MANY" -> "Too much in this photo to pick one organism: get closer to the one you mean.";
            default -> "The identification of " + target + " was not kept.";
        };
    }

    /** The model's reply for the form, or null when it gave nothing to show. */
    static JournalViews.@Nullable ModelAnswer answer(IdentifiedSighting.NotKept notKept) {
        observer.arguments("answer", i -> i.valueObject(notKept, "notKept")).throwWhenInvalid();
        if (notKept.commonName() == null && notKept.scientificName() == null && notKept.modelNote() == null) {
            return null;
        }
        return new JournalViews.ModelAnswer(notKept.commonName(), notKept.scientificName(), notKept.modelNote());
    }

    private static String named(IdentifiedSighting.NotKept notKept) {
        if (notKept.commonName() != null && !notKept.commonName().isBlank()) {
            return notKept.commonName();
        }
        return notKept.scientificName() == null ? UNNAMED : notKept.scientificName();
    }
}
