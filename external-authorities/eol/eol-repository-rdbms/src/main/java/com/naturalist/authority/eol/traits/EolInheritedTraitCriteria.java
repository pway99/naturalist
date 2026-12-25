package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.Criteria;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds an inherited link by the parts of its name, {@code <page digits>-<trait slug>}, which are what the table is
 * keyed by. A name that does not split into a page id and a slug names no stored link.
 *
 * @param pageId  the page that inherits the trait
 * @param traitPk the trait's slug
 */
record EolInheritedTraitCriteria(Long pageId, String traitPk) implements Criteria {

    private static final Pattern NAME = Pattern.compile("^([1-9][0-9]{0,17})-(.+)$");
    private static final Observer observer = Observer.forClass(EolInheritedTraitCriteria.class);

    /** The parts of {@code name}; null when it has no page-and-slug form, so it names no stored link. */
    static @Nullable EolInheritedTraitCriteria of(EolInheritedTraitName name) {
        observer.arguments("of", i -> i
                .entityName(name, "name"))
                .throwWhenInvalid();
        String value = NamedValues.value(name);
        Matcher matcher = value == null ? null : NAME.matcher(value);
        if (matcher == null || !matcher.matches()) return null;
        return new EolInheritedTraitCriteria(Long.valueOf(matcher.group(1)), matcher.group(2));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .atLeast(pageId, 1L, "pageId")
                .kebabFormat(traitPk, "traitPk");
    }
}
