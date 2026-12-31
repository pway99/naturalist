package com.naturalist.clues;

import com.naturalist.catalog.OrganismGroup;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * The words of the clues at the four levels, and nothing else. They are Pat's, cell by cell: change one only with him.
 * They say what is on record ("has been recorded"), never more, and never the answer's name.
 */
final class ClueWords {

    private static final Observer observer = Observer.forClass(ClueWords.class);

    /** Where a prompt says what the catalogue knows of the answer. */
    private static final String HINT = "[hint]";

    private static final Description INVITATION = new Description(
            "This one is not in our book yet. Do any live near you?",
            "Not catalogued yet. Does it live near you?",
            "Not catalogued yet. A sighting would be the first here.",
            "Not catalogued yet. A sighting would be its first record here.");

    /** For an answer the catalogue knows nothing of. */
    private static final Description NO_HINT = new Description("something", "something", "something", "an organism");

    private ClueWords() {
    }

    /**
     * The question of a clue whose answer is of {@code group}.
     *
     * @param group null when the answer is not catalogued
     */
    static Description prompt(ClueKind kind, @Nullable OrganismGroup group) {
        observer.arguments("prompt", i -> i
                .notNull(kind, "kind"))
                .throwWhenInvalid();
        if (group == null) return filled(question(kind), NO_HINT);
        return filled(question(kind), hint(group));
    }

    /** What is told of the answer, under its name. */
    static Description says(ClueKind kind) {
        observer.arguments("says", i -> i
                .notNull(kind, "kind"))
                .throwWhenInvalid();
        return switch (kind) {
            case EATEN_BY -> new Description(
                    "It was found eating one.",
                    "It has been recorded eating one.",
                    "It has been recorded feeding on this species.",
                    "Recorded as a consumer of this species.");
            case FLOWERS -> new Description(
                    "It was found on this flower.",
                    "It has been recorded at these flowers.",
                    "It has been recorded visiting these flowers.",
                    "Floral visits to this plant are on record.");
            case YOUNG_ON -> new Description(
                    "Its babies were found on this plant.",
                    "Its young have been recorded on this plant.",
                    "Its larvae have been recorded on this plant.",
                    "Recorded as a larval host plant.");
            case VISITORS -> new Description(
                    "It was found on the flowers.",
                    "It has been recorded at the flowers.",
                    "It has been recorded visiting the flowers.",
                    "Recorded as a floral visitor.");
            case YOUNG_OF -> new Description(
                    "Its babies were found on this plant.",
                    "Its young have been recorded on this plant.",
                    "Its larvae have been recorded on this plant.",
                    "Recorded with this plant as its larval host.");
            case EATS -> new Description(
                    "It was found eating this.",
                    "It has been recorded eating this.",
                    "It has been recorded feeding on this.",
                    "Recorded in its diet.");
        };
    }

    /** What a reader is asked when the answer is not catalogued. */
    static Description invitation() {
        return INVITATION;
    }

    private static Description question(ClueKind kind) {
        return switch (kind) {
            case EATEN_BY -> new Description(
                    "[hint] was found eating one. What was it?",
                    "[hint] has been recorded eating one. What was it?",
                    "[hint] has been recorded feeding on it. What was it?",
                    "[hint] is on record as a consumer of this species. Which?");
            case FLOWERS -> new Description(
                    "It was found on a flower. Which one?",
                    "It has been recorded at a flower. Which one?",
                    "It has been recorded visiting a plant's flowers. Which plant?",
                    "A floral visit is on record. To which plant?");
            case YOUNG_ON -> new Description(
                    "Its babies were found on a plant. Which one?",
                    "Its young have been recorded on a plant. Which one?",
                    "Its larvae have been recorded on a plant. Which one?",
                    "A larval host plant is on record. Which?");
            case VISITORS -> new Description(
                    "[hint] was found on its flowers. What was it?",
                    "[hint] has been recorded at its flowers. What was it?",
                    "[hint] has been recorded visiting its flowers. What was it?",
                    "[hint] is on record as a floral visitor. Which?");
            case YOUNG_OF -> new Description(
                    "Babies were found on it. Whose were they?",
                    "The young of [hint] have been recorded on it. Whose?",
                    "The larvae of [hint] have been recorded on it. Whose?",
                    "It is on record as the larval host of [hint]. Which?");
            case EATS -> new Description(
                    "It was found eating [hint]. What was it?",
                    "It has been recorded eating [hint]. What was it?",
                    "It has been recorded feeding on [hint]. What was it?",
                    "[hint] is on record in its diet. Which?");
        };
    }

    /** What the catalogue knows of the answer. A plant needs no hint: its two clues already say "flower" and "plant". */
    private static Description hint(OrganismGroup group) {
        return switch (group) {
            case INSECT -> new Description("something with six legs", "something with six legs",
                    "an insect", "an insect (Insecta)");
            case ARACHNID -> new Description("something with eight legs", "something with eight legs",
                    "an arachnid", "an arachnid (Arachnida)");
            case BIRD -> new Description("something with feathers", "something with feathers",
                    "a bird", "a bird (Aves)");
            case REPTILE -> new Description("something with scales", "something with scales",
                    "a reptile", "a reptile (Reptilia)");
            case PLANT -> NO_HINT;
        };
    }

    private static Description filled(Description question, Description hint) {
        return new Description(
                filled(question.preschool(), hint.preschool()),
                filled(question.elementary(), hint.elementary()),
                filled(question.secondary(), hint.secondary()),
                filled(question.university(), hint.university()));
    }

    private static String filled(String question, String hint) {
        return StringUtils.capitalize(question.replace(HINT, hint));
    }
}
