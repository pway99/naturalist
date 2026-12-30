package com.naturalist.arachnids;

import com.naturalist.ddd.NamedValues;
import com.naturalist.library.CladeStep;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

/**
 * Where a step of the arachnid tree-of-life trail links to, so the row never strands the naturalist outside a
 * console. A clade's {@link CladeStep#region() region} routes it to its in-console page: Arachnida and every clade
 * within it have their page here ({@code /arachnids/clades/{slug}}), plant clades belong to the plants console
 * ({@code /plants/clades/{slug}}), Vertebrata and the clades within it to the vertebrates console
 * ({@code /vertebrates/clades/{slug}}), and every other clade (the animal clades above Arachnida, Insecta and its
 * branches, the shared Eukaryota root) to the insects console ({@code /insects/clades/{slug}}). A plain node of
 * EOL's tree, which no clade bookmarks, has no clade page: it links to its taxon page in our own EOL browser
 * ({@code /eol/pages/{id}}), or nowhere when EOL gives it no page id. The mirror of the insects console's
 * {@code CladeNav.pageUrl} and the plants console's {@code PlantCladeTree.pageUrl}; the consoles share no
 * code, so the tiny routing rule lives once in each.
 */
public final class ArachnidCladeTree {

    private static final Observer observer = Observer.forClass(ArachnidCladeTree.class);

    private ArachnidCladeTree() {
    }

    /** The step's page, or null (shown as plain text) for an EOL node with no EOL page and, counted, for a
     * malformed step. */
    public static @Nullable String pageUrl(CladeStep step) {
        // a malformed step has no page: counted, and it renders as plain text
        if (observer.arguments("pageUrl", i -> i
                .valueObject(step, "step"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        if (step.kind() == CladeStep.Kind.EOL_NODE) {
            return step.node() == null ? null : "/eol/pages/" + NamedValues.value(step.node());
        }
        // a checked kebab-case slug, which is why plain concatenation is safe
        String slug = NamedValues.value(step.name());
        return switch (step.region()) {
            case ARACHNID -> "/arachnids/clades/" + slug;
            case PLANT -> "/plants/clades/" + slug;
            case VERTEBRATE -> "/vertebrates/clades/" + slug;
            case ANIMAL, ROOT -> "/insects/clades/" + slug;
        };
    }
}
