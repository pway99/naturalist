package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.library.CladeStep;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

/**
 * Where a step of the tree-of-life trail links to, by its {@link CladeStep#region() region}: Vertebrata and every clade
 * within it have their page here ({@code /vertebrates/clades/{slug}}), and every other clade in the console that owns it.
 * A plain node of EOL's tree, which no clade bookmarks, links to its taxon page in our own EOL browser, or nowhere when
 * EOL gives it no page id. The other organism consoles each hold the same small rule; the consoles share no code.
 */
public final class VertebrateCladeTree {

    private static final Observer observer = Observer.forClass(VertebrateCladeTree.class);

    private VertebrateCladeTree() {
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
            case VERTEBRATE -> "/vertebrates/clades/" + slug;
            case ARACHNID -> "/arachnids/clades/" + slug;
            case PLANT -> "/plants/clades/" + slug;
            case ANIMAL, ROOT -> "/insects/clades/" + slug;
        };
    }
}
