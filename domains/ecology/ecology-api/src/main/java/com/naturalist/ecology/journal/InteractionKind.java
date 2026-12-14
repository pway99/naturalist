package com.naturalist.ecology.journal;

import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * What one participant of a sighting was doing to another: a closed vocabulary, because patterns and
 * relationships group by it. {@code label} reads between two organisms ("bee collecting nectar from
 * clover"). {@code ontologyTerm} is the TraitBank predicate URI meaning the same thing, where the
 * TraitBank import holds one that clearly does; it is empty otherwise. The import held no
 * organism-to-organism predicate when this list was settled, so every term is empty today.
 */
public enum InteractionKind {

    NECTAR_FROM("collecting nectar from"),
    POLLEN_FROM("collecting pollen from"),
    EATS("eating"),
    LAYS_EGGS_IN("laying eggs in"),
    PARASITE_OF("parasitising"),
    PREYS_ON("preying on"),
    RESTS_ON("resting on"),
    VISITS("visiting"),
    GROWS_IN("growing in");

    private final String label;

    @Nullable
    private final String ontologyTerm;

    InteractionKind(String label) {
        this(label, null);
    }

    InteractionKind(String label, @Nullable String ontologyTerm) {
        this.label = label;
        this.ontologyTerm = ontologyTerm;
    }

    public String label() {
        return label;
    }

    public Optional<String> ontologyTerm() {
        return Optional.ofNullable(ontologyTerm);
    }
}
