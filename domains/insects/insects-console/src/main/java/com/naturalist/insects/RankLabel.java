package com.naturalist.insects;

import com.naturalist.observability.Observer;

import java.util.Locale;

/** Presentation helper: the human label for a rank ("Order", "Family"). */
public final class RankLabel {
    private static final Observer observer = Observer.forClass(RankLabel.class);

    private RankLabel() {
    }

    public static String of(InsectRankName rankName) {
        observer.arguments("of", i -> i
                .identifier(rankName, "rankName"))
                .throwWhenInvalid();
        String name = rankName.rank().name();               // e.g. "ORDER"
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
