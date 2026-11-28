package com.naturalist.plants;

import com.naturalist.observability.Observer;

import java.util.Locale;

/** Presentation helper: the human label for a rank ("Order", "Family"). Mirrors the insects RankLabel. */
public final class PlantRankLabel {

    private static final Observer observer = Observer.forClass(PlantRankLabel.class);

    private PlantRankLabel() {
    }

    public static String of(PlantRankName rankName) {
        observer.arguments("of", i -> i.identifier(rankName, "rankName")).throwWhenInvalid();
        String name = rankName.rank().name();               // e.g. "ORDER"
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
