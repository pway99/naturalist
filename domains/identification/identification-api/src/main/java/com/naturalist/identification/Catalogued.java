package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * What {@link IdentificationReceiver#commit} saved. {@code citations} is copied unmodifiable on construction; null
 * stays null and breaks the record's rules.
 *
 * @param landed    the identified rank
 * @param citations the citations the caller still has to write, in order; empty when there are none
 */
public record Catalogued(EntityRef landed, List<RankCitation> citations) implements ValueObject {

    public Catalogued {
        citations = citations == null ? null : Collections.unmodifiableList(new ArrayList<>(citations));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(landed, "landed")
                .observableCollection(citations, "citations");
    }
}
