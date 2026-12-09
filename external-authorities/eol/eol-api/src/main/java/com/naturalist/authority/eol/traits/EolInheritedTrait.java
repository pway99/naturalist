package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A link saying trait record {@code trait} also applies to {@code page} (EOL's inferred records): a link, never a
 * copy of the record.
 */
public record EolInheritedTrait(
        EolInheritedTraitName name,
        EolPageId page,
        EolTraitName trait
) implements NamedEntity<EolInheritedTraitName> {

    /** True when the name is the one {@link EolInheritedTraitName#of(EolPageId, EolTraitName)} gives the parts. */
    boolean nameMatchesParts() {
        return name != null && page != null && page.isValid() && trait != null && trait.isValid()
                && name.equals(EolInheritedTraitName.of(page, trait));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValue(page, "page")
                .entityName(trait, "trait")
                .isTrue(nameMatchesParts(), "nameMatchesParts");
    }
}
