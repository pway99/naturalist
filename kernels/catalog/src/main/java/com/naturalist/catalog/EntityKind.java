package com.naturalist.catalog;

import com.fasterxml.jackson.annotation.JsonValue;

/** What sort of thing an entity is, as a reader is told it: an insect, a plant, a compound. */
public enum EntityKind {

    INSECT("insect", "Insect"),
    ARACHNID("arachnid", "Arachnid"),
    VERTEBRATE("vertebrate", "Vertebrate"),
    PLANT("plant", "Plant"),
    COMPOUND("compound", "Compound"),
    PRODUCT("product", "Product"),
    GARDEN_PROGRAM("garden-program", "Garden program");

    private final String slug;
    private final String words;

    EntityKind(String slug, String words) {
        this.slug = slug;
        this.words = words;
    }

    /** The kind as JSON and the graph's colours spell it. */
    @JsonValue
    public String slug() {
        return slug;
    }

    /** The kind in words, as a legend and a card name it. */
    public String words() {
        return words;
    }
}
