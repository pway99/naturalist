package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A question a naturalist can follow from the focus of a {@link RelationshipView}: one for each kind of link the focus
 * has, in each direction.
 *
 * @param key     which question it is, the same at every focus ({@code larva-eats-from}: asked of the entry the link is
 *                from)
 * @param words   the question, at four levels
 * @param why     why the links hold when every answer has the same reason, else null
 * @param answers the entries it leads to, at least one: the catalogued ones first, then by label
 */
public record RelationshipQuestion(String key, Description words, @Nullable Description why,
                                   List<RelationshipAnswer> answers) implements ReadModel {

    /** False when the question gives the shared reason and an answer gives one too; vacuously true without answers. */
    public boolean sharedWhyStandsAlone() {
        return why == null || answers == null
                || answers.stream().filter(Objects::nonNull).allMatch(answer -> answer.why() == null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .kebabFormat(key, "key")
                .valueObject(words, "words")
                .valueObjectOrNull(why, "why")
                .notEmpty(answers, "answers")
                .observableCollection(answers, "answers")
                .isTrue(sharedWhyStandsAlone(), "sharedWhyStandsAlone");
    }
}
