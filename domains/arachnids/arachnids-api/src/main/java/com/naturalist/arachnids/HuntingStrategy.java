package com.naturalist.arachnids;

import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * The predatory hunting strategy employed by an arachnid species.
 * <p>
 * All garden arachnids documented in the garden are beneficial predators.
 * The hunting strategy governs microhabitat preference and the types of
 * pest species most effectively suppressed — a distinction that matters
 * for habitat management (leaving plant debris for ambush hunters, open
 * soil surfaces for active pursuers, tall vegetation for web builders).
 */
public enum HuntingStrategy {

    /**
     * Actively pursues prey across the substrate; requires open ground or
     * vegetation surfaces. Wolf spiders (Lycosidae) are the primary garden
     * representatives — fast, wide-ranging, and effective against crawling pests.
     */
    ACTIVE_PURSUIT,

    /**
     * Waits motionless for prey to approach; relies on camouflage or concealment.
     * Crab spiders (Thomisidae) ambush pollinators on flower heads; jumping spiders
     * (Salticidae) make calculated stalking leaps from a stationary starting position.
     */
    AMBUSH,

    /**
     * Constructs a silk web to passively intercept flying or crawling prey.
     * Orb weavers (Araneidae) and sheet web spiders are typical representatives.
     * Web placement in vegetation corridors maximises interception of flying pests.
     */
    WEB_BUILDER,

    /**
     * Constructs a burrow or retreat, ambushing prey at the entrance.
     * Less common in managed garden beds; more typical of undisturbed ground.
     */
    BURROW_AMBUSH;

    /**
     * The strategy a taxon hunts by, nearest first: its {@code own} where it states one (a species departing
     * from its family), else its {@code family}'s. Empty when neither is known. The one place this rule
     * lives: {@code ArachnidQuery.huntingStrategyOf} and the console both apply it to records they already
     * hold. An order has no strategy, so it passes neither.
     */
    public static Optional<HuntingStrategy> nearest(@Nullable HuntingStrategy own, @Nullable ArachnidFamily family) {
        if (own != null) {
            return Optional.of(own);
        }
        return family == null ? Optional.empty() : Optional.ofNullable(family.huntingStrategy());
    }
}
