package com.naturalist.arachnids;

import com.naturalist.observability.Observer;

/**
 * The line a rank page shows for a {@link HuntingStrategy}: its name and one short sentence on how a spider
 * that hunts this way takes its prey. Where an insect page shows a functional guild, an arachnid page shows
 * this. The switch has no default, so a new strategy does not compile until it has its sentence.
 */
public final class HuntingStrategyLabel {

    private static final Observer observer = Observer.forClass(HuntingStrategyLabel.class);

    private HuntingStrategyLabel() {
    }

    public static String sentence(HuntingStrategy strategy) {
        observer.arguments("sentence", i -> i
                .notNull(strategy, "strategy"))
                .throwWhenInvalid();
        return switch (strategy) {
            case AMBUSH -> "Ambush — sits still, often on a flower, and seizes prey that comes within reach";
            case ACTIVE_PURSUIT -> "Active pursuit — roams the ground and runs its prey down";
            case WEB_BUILDER -> "Web builder — spins a silk web that catches flying and crawling prey";
            case BURROW_AMBUSH -> "Burrow ambush — waits at the mouth of a burrow and strikes at passing prey";
        };
    }
}
