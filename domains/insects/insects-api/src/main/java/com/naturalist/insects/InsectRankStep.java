package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * One rung of the Linnaean ranks row: a ranked clade above the catalogue (Kingdom Animalia, Class Insecta) or one of
 * the catalogue's own ranks (an order, a family, a genus, a species).
 *
 * @param rank          the rank in words: "Kingdom", "Class", "Order", "Species"
 * @param label         the name at that rank ("Arthropoda", "Papilionidae", "Battus philenor")
 * @param clade         the clade's slug for a ranked clade, else null
 * @param slug          the catalogue's slug for one of its own ranks, else null
 * @param catalogueRoot whether this is the clade the whole catalogue sits under, Class Insecta: the last ranked clade
 *                      above the catalogue's own ranks
 * @param genusOrBelow  whether this is a genus or a species, whose names are written in italics
 * @param peers         the other catalogues at this rank, for a ranked clade; empty otherwise
 */
public record InsectRankStep(String rank, String label, @Nullable CladeName clade, @Nullable String slug,
                             boolean catalogueRoot, boolean genusOrBelow,
                             List<InsectRankPeer> peers) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(rank, "rank")
                .notBlank(label, "label")
                .entityNameOrNull(clade, "clade")
                .whenNotNull(slug, c -> c.notBlank(slug, "slug"))
                .isTrue(clade == null || slug == null, "cladeOrSlug")
                .isTrue(!catalogueRoot || clade != null, "catalogueRootIsClade")
                .isTrue(!genusOrBelow || clade == null, "genusOrBelowIsNotClade")
                .observableCollection(peers, "peers");
    }
}
