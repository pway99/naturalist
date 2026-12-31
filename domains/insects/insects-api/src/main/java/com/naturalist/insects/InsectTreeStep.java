package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One step of a tree row the naturalist app draws, as the console's context bar shows it: a node of EOL's tree or one
 * of our clades.
 *
 * @param label   what the step is shown as ("Arthropoda", "Bilateria")
 * @param rank    the Linnaean rank it holds in words ("Phylum"), or null for an unranked clade, which the row marks as
 *                a plain clade
 * @param clade   the clade's slug, or null for a plain node of EOL's tree that no clade bookmarks
 * @param eolPage the EOL page the step stands on, or null when it stands on none
 */
public record InsectTreeStep(String label, @Nullable String rank, @Nullable CladeName clade, @Nullable EolPageId eolPage)
        implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(label, "label")
                .whenNotNull(rank, c -> c.notBlank(rank, "rank"))
                .entityNameOrNull(clade, "clade")
                .namedValueOrNull(eolPage, "eolPage");
    }
}
