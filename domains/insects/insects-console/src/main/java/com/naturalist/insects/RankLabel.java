package com.naturalist.insects;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Locale;

/** Presentation helper: the human label for a rank ("Order", "Family"). */
public final class RankLabel {
    private static final Observer observer = Observer.forClass(RankLabel.class);

    private RankLabel() {
    }

    public static String of(InsectRankName rankName) {
        // a missing or malformed rank has no label: counted, and the page renders on without one
        if (observer.arguments("of", i -> i
                .identifier(rankName, "rankName"))
                .observe(Level.WARN)
                .isNotValid()) {
            return "";
        }
        String name = rankName.rank().name();               // e.g. "ORDER"
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
