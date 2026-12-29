package com.naturalist.vertebrates;

/**
 * Which kind of vertebrate an order's animals are, as a person sorts them on sight. A bird is a reptile by descent, and
 * the tree of life says so through the clades ({@code aves} under {@code reptilia}); here {@code REPTILE} means the
 * others: snakes, lizards, turtles.
 * <p>
 * It is recorded once, on the {@link VertebrateOrder}, and every lower rank takes its order's. It decides which list a
 * rank is in and which safety lines a page carries. It never decides which facts a rank may show: a fact is there
 * because someone recorded it.
 */
public enum VertebrateGroup {
    BIRD,
    REPTILE
}
