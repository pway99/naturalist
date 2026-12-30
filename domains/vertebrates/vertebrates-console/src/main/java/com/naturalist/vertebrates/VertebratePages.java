package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;

/** The address of each rank's page, the one place it is written: the pages and the search linker both read it. */
public final class VertebratePages {

    private static final Observer observer = Observer.forClass(VertebratePages.class);

    private VertebratePages() {
    }

    public static String of(VertebrateRankName name) {
        observer.arguments("of", i -> i
                .identifier(name, "name"))
                .throwWhenInvalid();
        // a checked kebab-case slug, which is why plain concatenation is safe
        return switch (name) {
            case VertebrateOrderName order -> "/vertebrates/orders/" + NamedValues.value(order);
            case VertebrateFamilyName family -> "/vertebrates/families/" + NamedValues.value(family);
            case VertebrateGenusName genus -> "/vertebrates/genera/" + NamedValues.value(genus);
            case VertebrateSpeciesName species -> "/vertebrates/" + NamedValues.value(species);
        };
    }

    /** Where an admin's Redescribe button posts to: the rank's page address, a species' under a segment of its own. */
    static String redescribe(VertebrateRankName name) {
        observer.arguments("redescribe", i -> i
                .identifier(name, "name"))
                .throwWhenInvalid();
        String page = name instanceof VertebrateSpeciesName species
                ? "/vertebrates/species/" + NamedValues.value(species)
                : of(name);
        return "/admin" + page + "/redescribe";
    }
}
