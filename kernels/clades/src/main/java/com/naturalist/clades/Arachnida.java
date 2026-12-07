package com.naturalist.clades;

import com.naturalist.fieldnotes.Description;

import java.util.Optional;

public record Arachnida() implements Clade {

    private static final Description DESCRIPTION = new Description(
            """
                    Arachnids are little animals with eight legs and a body in two \
                    pieces. They have no wings and no antennae. Spiders are \
                    arachnids, and so are daddy longlegs, mites, ticks and scorpions.""",
            """
                    Arachnida is the part of the arthropod tree that has eight legs \
                    and a body split into two parts: a front part called the \
                    cephalothorax, which carries the legs and the mouthparts, and a \
                    rear part called the abdomen. Arachnids have no antennae and \
                    never have wings. Instead of jaws they have a pair of small \
                    fang-like or pincer-like mouthparts called chelicerae. Spiders, \
                    harvestmen, mites, ticks, scorpions and pseudoscorpions are all \
                    arachnids. A young spider hatches looking like a tiny adult and \
                    simply grows, shedding its skin as it does; it does not change \
                    through a pupa. Spiders are not insects — they are arachnids, \
                    with a different body plan.""",
            """
                    Class Arachnida is a major clade of chelicerate arthropods, with \
                    over 100,000 described species. Diagnostic features include a \
                    two-tagma body (prosoma, or cephalothorax, and opisthosoma, or \
                    abdomen), four pairs of walking legs, no antennae, no wings, and \
                    a pair of chelicerae in front of a pair of pedipalps. Most are \
                    predators of small animals; the mites and ticks include many \
                    parasites and detritivores. Development is direct: spiders and \
                    their relatives hatch as small versions of the adult and grow by \
                    moulting, with no larval or pupal stage of the insect kind. \
                    Orders include Araneae (spiders), Opiliones (harvestmen), \
                    Scorpiones (scorpions), Pseudoscorpiones (pseudoscorpions) and \
                    the Acari (mites and ticks).""",
            """
                    Class Arachnida within Chelicerata, in Arthropoda — a sister \
                    lineage to Insecta, not an ancestor of it: the two share the \
                    arthropod body plan and nothing closer. Arachnids are the \
                    terrestrial chelicerates, with book lungs or tracheae, \
                    malpighian tubules or coxal glands for excretion, and external \
                    digestion followed by fluid feeding. Early fossil scorpions are \
                    Silurian, and the terrestrial radiation is well documented by \
                    the Devonian Rhynie chert. Ordinal relationships within the \
                    class, and whether the Acari are monophyletic, remain debated. \
                    This kernel records the class as a single node under Arthropoda \
                    and leaves the orders to the arachnids domain's own rank \
                    chain, because arachnids carry no clade-attached traits yet — \
                    in particular no life-stage trait, as development is direct.""");

    @Override
    public String slug() {
        return "arachnida";
    }

    @Override
    public String displayName() {
        return "Arachnida";
    }

    @Override
    public Description description() {
        return DESCRIPTION;
    }

    @Override
    public Optional<Clade> parent() {
        return Optional.of(new Arthropoda());
    }
}
