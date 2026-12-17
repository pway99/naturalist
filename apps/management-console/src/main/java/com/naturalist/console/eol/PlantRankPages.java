package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.plants.PlantCommand;
import com.naturalist.plants.PlantQuery;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The plants' catalogue for the EOL page backfill: each rank kind paged through {@link PlantQuery}, placed under
 * Archaeplastida, and given its page through {@link PlantCommand}.
 */
@Component
class PlantRankPages implements RankPages {

    /** The plants' anchor: EOL files land plants under Archaeplastida, with no class between. */
    private static final String ANCHOR = "Archaeplastida";

    private final PlantQuery query;
    private final PlantCommand command;

    PlantRankPages(PlantQuery query, PlantCommand command) {
        this.query = Objects.requireNonNull(query, "query");
        this.command = Objects.requireNonNull(command, "command");
    }

    @Override
    public List<RankKind<?>> kinds() {
        return List.of(
                new RankKind<>("plantOrder", request -> query.orders().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(NamedValues.value(rank.order()), null, null, null),
                        (rank, page) -> command.orders().update(rank.withEolPage(page))),
                new RankKind<>("plantFamily", request -> query.families().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(scientific(rank.orderName()), NamedValues.value(rank.family()), null, null),
                        (rank, page) -> command.families().update(rank.withEolPage(page))),
                new RankKind<>("plantGenus", request -> query.genera().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(null, NamedValues.value(rank.family()), NamedValues.value(rank.genus()), null),
                        (rank, page) -> command.genera().update(rank.withEolPage(page))),
                new RankKind<>("plantSpecies", request -> query.species().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(null, null, scientific(rank.genusName()),
                                scientific(rank.genusName()) + " " + NamedValues.value(rank.epithet())),
                        (rank, page) -> command.species().update(rank.withEolPage(page))));
    }

    @Override
    public Map<EolPageId, ?> ranksOnPages(Set<EolPageId> pages) {
        return query.eolPages().ranksOnPages(pages);
    }

    private static EolProposedLineage lineage(@Nullable String order, @Nullable String family, @Nullable String genus,
                                              @Nullable String species) {
        return new EolProposedLineage(ANCHOR, null, order, family, genus, species);
    }

    /** An order's, family's or genus's scientific name from its slug, which is its one word. */
    private static String scientific(EntityName slug) {
        return StringUtils.capitalize(NamedValues.value(slug));
    }
}
