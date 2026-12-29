package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.InsectCommand;
import com.naturalist.insects.InsectQuery;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The insects' catalogue for the EOL page backfill: each rank kind paged through {@link InsectQuery}, placed under
 * Animalia and Insecta, and given its page through {@link InsectCommand}.
 */
@Component
class InsectRankPages implements RankPages {

    private static final Observer observer = Observer.forClass(InsectRankPages.class);

    private static final String KINGDOM = "Animalia";
    private static final String ANCHOR = "Insecta";

    private final InsectQuery query;
    private final InsectCommand command;

    InsectRankPages(InsectQuery query, InsectCommand command) {
        this.query = query;
        this.command = command;
    }

    @Override
    public List<RankKind<?>> kinds() {
        return List.of(
                new RankKind<>("insectOrder", request -> query.orders().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(NamedValues.value(rank.order()), null, null, null),
                        (rank, page) -> rank.withEolPage(page), command.orders()::update),
                new RankKind<>("insectFamily", request -> query.families().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(scientific(rank.orderName()), NamedValues.value(rank.family()), null, null),
                        (rank, page) -> rank.withEolPage(page), command.families()::update),
                new RankKind<>("insectGenus", request -> query.genera().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(null, scientific(rank.familyName()), NamedValues.value(rank.genus()), null),
                        (rank, page) -> rank.withEolPage(page), command.genera()::update),
                new RankKind<>("insectSpecies", request -> query.species().findPage(request), rank -> rank.eolPage(),
                        rank -> lineage(null, null, scientific(rank.genusName()),
                                scientific(rank.genusName()) + " " + NamedValues.value(rank.epithet())),
                        (rank, page) -> rank.withEolPage(page), command.species()::update));
    }

    @Override
    public Map<EolPageId, ?> ranksOnPages(Set<EolPageId> pages) {
        observer.arguments("ranksOnPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        return query.eolPages().ranksOnPages(pages);
    }

    private static EolProposedLineage lineage(@Nullable String order, @Nullable String family, @Nullable String genus,
                                              @Nullable String species) {
        return new EolProposedLineage(KINGDOM, ANCHOR, order, family, genus, species);
    }

    /** An order's, family's or genus's scientific name from its slug, which is its one word. */
    private static String scientific(EntityName slug) {
        return StringUtils.capitalize(NamedValues.value(slug));
    }
}
