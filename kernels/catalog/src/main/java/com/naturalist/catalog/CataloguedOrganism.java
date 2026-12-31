package com.naturalist.catalog;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import com.naturalist.taxonomy.ScientificName;
import java.util.function.Consumer;

/**
 * An organism of any rank that a domain has catalogued, with the EOL page it stands on.
 *
 * @param label          the common name, or the scientific name when it has none
 * @param scientificName a species' two-part name, or the name of a higher rank
 */
public record CataloguedOrganism(EntityRef ref, EolPageId page, OrganismGroup group, DisplayName label,
                                 ScientificName scientificName) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(ref, "ref")
                .namedValue(page, "page")
                .notNull(group, "group")
                .namedValue(label, "label")
                .namedValue(scientificName, "scientificName");
    }
}
