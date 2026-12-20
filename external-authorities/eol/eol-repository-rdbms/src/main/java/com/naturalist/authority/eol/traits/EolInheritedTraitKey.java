package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The parts of an inherited link's name, {@code <page digits>-<trait slug>}, which is what the table is keyed by. A
 * name that does not split into a page id and a slug names no stored link.
 */
final class EolInheritedTraitKey {

    private static final Pattern NAME = Pattern.compile("^([1-9][0-9]{0,17})-(.+)$");
    private static final Observer observer = Observer.forClass(EolInheritedTraitKey.class);

    final Long pageId;
    final String traitPk;

    private EolInheritedTraitKey(Long pageId, String traitPk) {
        this.pageId = pageId;
        this.traitPk = traitPk;
    }

    /** The parts of {@code name}; null when it has no page-and-slug form, so it names no stored link. */
    static @Nullable EolInheritedTraitKey of(EolInheritedTraitName name) {
        observer.arguments("of", i -> i
                .entityName(name, "name"))
                .throwWhenInvalid();
        String value = NamedValues.value(name);
        Matcher matcher = value == null ? null : NAME.matcher(value);
        if (matcher == null || !matcher.matches()) return null;
        return new EolInheritedTraitKey(Long.valueOf(matcher.group(1)), matcher.group(2));
    }
}
