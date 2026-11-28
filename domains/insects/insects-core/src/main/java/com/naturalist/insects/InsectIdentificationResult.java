package com.naturalist.insects;

import com.naturalist.ddd.WebAddress;
import com.naturalist.taxonomy.TaxonomicClassification;
import org.jspecify.annotations.Nullable;

import java.util.List;
import com.naturalist.observation.Identification;

/**
 * Domain-typed result of vision identification — carries the identified rank
 * entity (polymorphic), taxonomy, identification metadata, structured
 * features, and an optional reference URL suggested by the vision model.
 */
record InsectIdentificationResult(
        IdentifiedRankEntity identifiedEntity,
        TaxonomicClassification taxonomy,
        Identification identification,
        List<String> features,
        @Nullable WebAddress referenceUrl
) {
}
