package com.naturalist.insects;

import com.naturalist.authority.Citation;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

public record InsectCitations(
        InsectRankName subject,
        List<RankedCitation> citations
) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .identifier(subject, "subject")
                .valueObjectCollection(citations, "citations");
    }

    public record RankedCitation(
            Citation citation,
            InsectRankName attachedAt,
            @Nullable String note
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedEntity(citation, "citation")
                    .identifier(attachedAt, "attachedAt");
        }
    }
}
