package com.naturalist.insects;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Locale;

/** Presentation helper: the human label for a rank ("Order", "Family"). */
public final class RankLabel {
    private static final Observer observer = Observer.forClass(RankLabel.class);

    private RankLabel() {
    }

    public static String of(InsectRankName rankName) {
        MethodObserver methodObserver = observer.forMethod("of");
        // a missing rank has no label: counted, and the page renders on without one
        if (methodObserver.arguments(i -> i
                .notNull(rankName, "rankName"))
                .observe(Level.WARN)
                .isNotValid()) {
            return "";
        }
        // a stored rank whose slug is off still knows its rank: counted, labelled all the same
        methodObserver.arguments(i -> i
                .identifier(rankName, "rankName"))
                .observe(Level.WARN);
        String name = rankName.rank().name();               // e.g. "ORDER"
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
