package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;

/**
 * Natural key of an inherited trait link: the page's digits, a hyphen, and the trait's name, e.g.
 * {@code 1045608-r573-pk1}.
 */
public final class EolInheritedTraitName extends EntityName {

    private static final Observer observer = Observer.forClass(EolInheritedTraitName.class);

    private EolInheritedTraitName(String value) {
        super(value);
    }

    public static EolInheritedTraitName of(String slug) {
        return new EolInheritedTraitName(slug);
    }

    /** The name of the link saying record {@code trait} also applies to {@code page}. */
    public static EolInheritedTraitName of(EolPageId page, EolTraitName trait) {
        observer.arguments("of", i -> i
                .namedValue(page, "page")
                .entityName(trait, "trait"))
                .throwWhenInvalid();
        return new EolInheritedTraitName(NamedValues.value(page) + "-" + NamedValues.value(trait));
    }

    @Override
    protected int maxLength() {
        return 48;
    }
}
