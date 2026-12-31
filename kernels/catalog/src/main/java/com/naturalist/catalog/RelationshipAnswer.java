package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One answer to a {@link RelationshipQuestion}: the entry it leads to, which is a node of the same view.
 *
 * @param id        the id of the answer's node
 * @param why       why this link holds, null when the question's {@code why} covers it or nobody says
 * @param inherited the label of the genus or family that owns the link when it was re-sourced to a species, else null
 */
public record RelationshipAnswer(String id, @Nullable Description why, @Nullable DisplayName inherited)
        implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(id, "id")
                .valueObjectOrNull(why, "why")
                .namedValueOrNull(inherited, "inherited");
    }
}
