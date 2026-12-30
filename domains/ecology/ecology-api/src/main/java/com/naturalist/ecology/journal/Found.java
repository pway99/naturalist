package com.naturalist.ecology.journal;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * What one {@link StakeoutFind} records: a visitor to a watched organism, or something spotted in a watched zone.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Found.Visitor.class, name = "VISITOR"),
        @JsonSubTypes.Type(value = Found.Spotted.class, name = "SPOTTED")
})
public sealed interface Found extends ValueObject {

    /** The organism found, null when it is described in words only. */
    @Nullable
    EntityRef subject();

    /** How many, null when the naturalist did not say. */
    @Nullable
    Integer count();

    /** One kind of visitor that came to the watched organism, how it met it, and how many. */
    record Visitor(EntityRef subject, InteractionKind kind, Integer count) implements Found {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(subject, "subject")
                    .notNull(kind, "kind")
                    .atLeast(count, 1, "countPositive");
        }
    }

    /**
     * Something seen in the watched zone: named from the catalogue, described in the naturalist's own words, or both,
     * with where they looked and how many.
     */
    record Spotted(@Nullable EntityRef subject, @Nullable String words, @Nullable LookedWhere where,
                   @Nullable Integer count) implements Found {

        /** The longest description in the naturalist's own words. */
        public static final int MAX_WORDS_LENGTH = 200;

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObjectOrNull(subject, "subject")
                    .isTrue(namedOrDescribed(), "namedOrDescribed")
                    .isTrue(wordsNotBlankBesideAName(), "words")
                    .whenNotNull(words, c -> c.maxLength(words, MAX_WORDS_LENGTH, "words"))
                    .atLeastOrNull(count, 1, "countPositive");
        }

        private boolean namedOrDescribed() {
            return subject != null || words != null && !words.isBlank();
        }

        /** Words are left out, not blank. Without a name, {@code namedOrDescribed} says so. */
        private boolean wordsNotBlankBesideAName() {
            return subject == null || words == null || !words.isBlank();
        }
    }
}
