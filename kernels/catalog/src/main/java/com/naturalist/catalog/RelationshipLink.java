package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A link of a {@link RelationshipView}, between two of its nodes, in words.
 *
 * @param from      the id of the node the link is from
 * @param to        the id of the node the link is to
 * @param label     what the one does to the other ("larva eats")
 * @param why       why the link holds, when the owning domain says
 * @param inherited the label of the genus or family that owns the link when it was re-sourced to a species, else null
 */
public record RelationshipLink(String from, String to, String label, @Nullable Description why,
                               @Nullable DisplayName inherited) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(from, "from")
                .notBlank(to, "to")
                .notBlank(label, "label")
                .valueObjectOrNull(why, "why")
                .namedValueOrNull(inherited, "inherited");
    }
}
