package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** Where a taxon or synonym came from: the contributing dataset, its source and a further-information link. */
public record EolProvenance(
        String datasetId,
        String source,
        @Nullable WebAddress furtherInformation
) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(datasetId, "datasetId")
                .notBlank(source, "source")
                .whenNotNull(furtherInformation, c -> c
                        .webAddress(furtherInformation, "furtherInformation"));
    }
}
