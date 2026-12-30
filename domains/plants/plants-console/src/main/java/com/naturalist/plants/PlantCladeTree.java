package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.library.CladeStep;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

/**
 * Where a step of the plant tree-of-life trail links to, so the breadcrumb never strands the naturalist in the
 * shared tree-of-life browser. A clade's {@link CladeStep#region() region} routes it to its in-console page:
 * Arachnida and the clades within it cross into the <em>arachnids</em> console ({@code /arachnids/clades/{slug}}),
 * Vertebrata and the clades within it into the <em>vertebrates</em> console ({@code /vertebrates/clades/{slug}}),
 * the other animal clades into the <em>insects</em> console ({@code /insects/clades/{slug}}); plant clades and the
 * shared Eukaryota root stay in the plants console ({@code /plants/clades/{slug}}), each domain owning the root's
 * page, showing its own organisms and offering the other kingdoms as children. A plain node of EOL's tree, which no
 * clade bookmarks, has no clade page: it links to its taxon page in our own EOL browser ({@code /eol/pages/{id}}),
 * or nowhere when EOL gives it no page id.
 * The mirror of the insects console's {@code CladeNav.pageUrl} and the arachnids console's
 * {@code ArachnidCladeTree.pageUrl}; the consoles share no code, so the tiny routing rule lives once in each.
 */
public final class PlantCladeTree {

    private static final Observer observer = Observer.forClass(PlantCladeTree.class);

    private PlantCladeTree() {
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
            case VERTEBRATE -> "/vertebrates/clades/" + slug;
            case ANIMAL -> "/insects/clades/" + slug;
            case PLANT, ROOT -> "/plants/clades/" + slug;
        };
    }
}
