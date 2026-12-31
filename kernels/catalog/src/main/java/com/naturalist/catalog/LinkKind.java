package com.naturalist.catalog;

import com.naturalist.fieldnotes.Description;

import java.util.Locale;

/**
 * The kinds of link the catalogue holds. Each has the label the graph draws on it, and the question a naturalist is
 * offered at either of its ends, at four levels. A new kind cannot be added without its questions. The order the
 * questions are asked in is {@link RelationshipView}'s, not this enum's: a new kind must be given its places there, or
 * nobody is asked about it.
 */
public enum LinkKind {

    /** An insect, and a plant its larva feeds on. */
    LARVA_EATS("larva eats",
        new Description("What do its babies eat?", "What do its young eat?",
                "Which plants do its larvae feed on?", "What are its larval host plants?"),
        new Description("Whose babies eat it?", "Whose young eat it?",
                "Which insects' larvae feed on it?", "Which insects use it as a larval host?")),

    /** An insect, and a plant the adult takes nectar from. */
    DRINKS_NECTAR("adult drinks nectar",
            new Description("Where does it go for a sweet drink?", "Where does it drink nectar?",
                    "Which flowers do the adults visit for nectar?", "What are its adult nectar sources?"),
            new Description("Who comes for a sweet drink?", "Who drinks its nectar?",
                    "Which insects visit its flowers for nectar?", "Which adult insects take nectar from it?")),

    /** An insect, and a compound it keeps for its defence. */
    STORES_AS_ARMOUR("stores as armour",
            new Description("How does it stay safe?", "How does it protect itself?",
                    "Which chemicals does it store for defence?", "Which defensive compounds does it sequester?"),
            new Description("Who borrows it to stay safe?", "Who borrows it for protection?",
                    "Which insects store it as a defence?", "Which insects sequester it?")),

    /** A plant, and a compound it makes. */
    MAKES("makes",
            new Description("What does it make inside?", "What does it make?",
                    "Which chemicals does it make?", "Which compounds does it synthesise?"),
            new Description("Who makes it?", "Which plant makes it?",
                    "Which plants make this chemical?", "Which plants synthesise it?")),

    /** A plant, and the garden work that looks after it. */
    PROTECTED_BY("protected by",
            new Description("How do we help it?", "How do we look after it?",
                    "What garden work protects it?", "Which management practices protect it?"),
            new Description("Who does this help?", "What does this protect?",
                    "Which plants does this work protect?", "Which plants does this practice protect?")),

    /** A garden product, and a compound in it. */
    CONTAINS("contains",
            new Description("What is inside it?", "What is in it?",
                    "Which chemicals does it contain?", "What are its active compounds?"),
            new Description("What is it used in?", "Which products contain it?",
                    "Which garden products contain it?", "Which products are formulated with it?"));

    private final String label;
    private final Description askedOfFrom;
    private final Description askedOfTo;

    LinkKind(String label, Description askedOfFrom, Description askedOfTo) {
        this.label = label;
        this.askedOfFrom = askedOfFrom;
        this.askedOfTo = askedOfTo;
    }

    /** What the one end does to the other, as the graph draws it on the link ("larva eats"). */
    public String label() {
        return label;
    }

    /** The question asked at the entry the link is from. */
    public Description askedOfFrom() {
        return askedOfFrom;
    }

    /** The question asked at the entry the link is to. */
    public Description askedOfTo() {
        return askedOfTo;
    }

    /** The kind as a stable, kebab-case key ("larva-eats"). */
    String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
