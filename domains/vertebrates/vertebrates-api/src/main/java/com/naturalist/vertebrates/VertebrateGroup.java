package com.naturalist.vertebrates;

/**
 * The everyday sorting of vertebrates, as a person does it on sight: is it a bird or a reptile? {@code REPTILE} means
 * snakes, lizards and turtles.
 * <p>
 * It is not a clade. By descent a bird is a reptile, and {@link VertebrateOrder#placedIn} says so ({@code aves} sits
 * inside {@code reptilia}), but nobody who opens the reptiles page expects a robin there.
 * <p>
 * It is recorded once, on the {@link VertebrateOrder}, and every lower rank takes its order's. It decides which list a
 * rank is in and which safety lines a page carries. It never decides which facts a rank may show: a fact is there
 * because someone recorded it.
 */
public enum VertebrateGroup {
    BIRD,
    REPTILE
}
