package com.naturalist.arachnids;

import com.naturalist.clades.Arachnida;
import com.naturalist.clades.Clade;
import com.naturalist.clades.CladeCatalog;
import com.naturalist.clades.CladeTraversal;
import com.naturalist.clades.Plantae;
import com.naturalist.observability.Observer;

import java.util.List;

/**
 * Navigation over the shared clade tree for the arachnids console's Tree of Life row. Arachnida and every
 * clade within it have their page here; plant clades belong to the plants console, and every other clade
 * (the animal clades above Arachnida, Insecta and its branches, the shared Eukaryota root) to the insects
 * console, so the row never strands the naturalist outside a console.
 */
public final class ArachnidCladeTree {

    private static final Observer observer = Observer.forClass(ArachnidCladeTree.class);

    private ArachnidCladeTree() {
    }

    /** Direct child clades — the narrower branches to drill into. */
    public static List<Clade> narrower(Clade clade) {
        observer.arguments("narrower", i -> i
                .notNull(clade, "clade"))
                .throwWhenInvalid();
        return CladeCatalog.childrenOf(clade);
    }

    /** The in-console page for a clade. */
    public static String pageUrl(Clade clade) {
        observer.arguments("pageUrl", i -> i
                .notNull(clade, "clade"))
                .throwWhenInvalid();
        if (isArachnid(clade)) {
            return "/arachnids/clades/" + clade.slug();
        }
        return isPlant(clade) ? "/plants/clades/" + clade.slug() : "/insects/clades/" + clade.slug();
    }

    /** A clade belongs to the arachnid catalog iff its lineage passes through Arachnida. */
    public static boolean isArachnid(Clade clade) {
        observer.arguments("isArachnid", i -> i
                .notNull(clade, "clade"))
                .throwWhenInvalid();
        return CladeTraversal.ancestry(clade).stream().anyMatch(node -> node instanceof Arachnida);
    }

    private static boolean isPlant(Clade clade) {
        return CladeTraversal.ancestry(clade).stream().anyMatch(node -> node instanceof Plantae);
    }
}
