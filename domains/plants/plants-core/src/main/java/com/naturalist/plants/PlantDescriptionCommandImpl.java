package com.naturalist.plants;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Describes the orders, families, genera and species that still hold the placeholder: reads the ranks (one read per
 * kind), keeps the placeholders, has {@link PlantRankDescriber} write every description from EOL's facts for the
 * ranks' pages, found by placing the one lineage the ranks hold between them (Archaeplastida, an order, a family, a
 * genus, a binomial), outside any transaction as it calls a model; then saves each real description and cites the
 * facts it states. A rank gone from the catalogue or no longer the placeholder is skipped and counted at INFO
 * ({@code rankCatalogued}, {@code isPlaceholder}); a stored rank that breaks its own rules is skipped and counted at
 * WARN before its model call; a rank the writer fell back on keeps the placeholder, cites nothing and is counted at
 * WARN. A rank whose save fails is noticed and keeps the placeholder, and the next rank is still saved. None of
 * those throws: the work runs in the background and has no caller to answer. Plants keeps no features, so only
 * descriptions and citations are written. The identification receivers never queue a species (they describe it
 * inline); a species arrives only from the admin's Redescribe button.
 */
@DomainService
class PlantDescriptionCommandImpl implements PlantCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(PlantDescriptionCommandImpl.class);

    /** The kingdom every plant rank sits in, which EOL's placement uses to tell homonyms apart. */
    private static final String ANCHOR = "Archaeplastida";

    /**
     * What the catalogue holds of a rank that still has the placeholder: its name for the writer, the names it
     * contributes to the lineage, the counted name of its kind, how to build its record with a new description, and how
     * to store that record.
     */
    private record Stored<R extends NamedEntity<?>>(String displayName, Description description, @Nullable String order,
                                                    @Nullable String family, @Nullable String genus,
                                                    @Nullable String species, String kind,
                                                    Function<Description, R> build, Consumer<R> update) {
    }

    private final PlantRankDescriber describer;
    private final PlantQuery plantQuery;
    private final PlantEntityCommands commands;

    PlantDescriptionCommandImpl(PlantRankDescriber describer, PlantQuery plantQuery, PlantEntityCommands commands) {
        Objects.requireNonNull(describer, "describer");
        Objects.requireNonNull(plantQuery, "plantQuery");
        Objects.requireNonNull(commands, "commands");
        this.describer = describer;
        this.plantQuery = plantQuery;
        this.commands = commands;
    }

    @Override
    public void describe(Set<PlantRankName> ranks) {
        MethodObserver methodObserver = observer.forMethod("describe");
        methodObserver.arguments(i -> i
                .notNull(ranks, "ranks"))
                .throwWhenInvalid();
        for (PlantRankName rank : ranks) {
            methodObserver.arguments(i -> i
                    .observable(rank, "ranks")
                    .isTrue(rank instanceof PlantOrderName || rank instanceof PlantFamilyName
                            || rank instanceof PlantGenusName || rank instanceof PlantSpeciesName,
                            "rankDescribable"))
                    .throwWhenInvalid();
        }
        if (ranks.isEmpty()) {
            return;
        }

        Map<PlantRankName, Stored<?>> placeholders = placeholders(ranks, stored(ranks, methodObserver), methodObserver);
        if (placeholders.isEmpty()) {
            return;
        }

        Map<PlantRankName, String> names = new LinkedHashMap<PlantRankName, String>();
        placeholders.forEach((rank, found) -> names.put(rank, found.displayName()));
        Map<PlantRankName, PlantRankDescriber.DescribedRank> described =
                describer.describe(names, lineageOf(placeholders), null);

        for (Map.Entry<PlantRankName, Stored<?>> entry : placeholders.entrySet()) {
            PlantRankName rank = entry.getKey();
            PlantRankDescriber.DescribedRank result = described.get(rank);
            // The placeholder states no fact and is no description: the rank keeps it, counted at WARN under the
            // kind of rank.
            if (methodObserver.state(s -> s
                    .isTrue(result != null && !Boolean.TRUE.equals(result.written().fallback()),
                            descriptionWritten(rank)))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            if (!save(entry.getValue(), result.written().description(), methodObserver)) {
                continue;
            }
            // Cited after the description is saved: a citation never describes text that was not kept.
            describer.cite(rank, result.citations());
        }
    }

    /**
     * Stores {@code stored}'s rank with {@code description}; true when it was stored. The record is built and observed
     * first: one that breaks its rules is counted at WARN under its kind and never stored. A store that fails is
     * noticed, and the rank keeps the placeholder; the batch goes on to the next rank either way.
     */
    private static <R extends NamedEntity<?>> boolean save(Stored<R> stored, Description description,
                                                           MethodObserver methodObserver) {
        R updated = stored.build().apply(description);
        if (methodObserver.state(s -> s
                .namedEntity(updated, stored.kind()))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        try {
            stored.update().accept(updated);
        } catch (RuntimeException e) {
            // the rank keeps the placeholder; the batch goes on to the next rank
            methodObserver.noticeError("sqlUpdateRank", e, Handling.SWALLOWED);
            return false;
        }
        return true;
    }

    /**
     * The ranks of {@code ranks} that {@code stored} holds with the placeholder, in {@code ranks}' order; a rank not
     * catalogued, or no longer the placeholder, is counted at INFO.
     */
    private static Map<PlantRankName, Stored<?>> placeholders(Set<PlantRankName> ranks, Map<PlantRankName, Stored<?>> stored,
                                                              MethodObserver methodObserver) {
        Map<PlantRankName, Stored<?>> placeholders = new LinkedHashMap<PlantRankName, Stored<?>>();
        for (PlantRankName rank : ranks) {
            Stored<?> found = stored.get(rank);
            if (methodObserver.state(s -> s
                    .notNull(found, "rankCatalogued"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                continue;
            }
            if (methodObserver.state(s -> s
                    .isTrue(RankDescriptionWriter.isPlaceholder(found.description()), "isPlaceholder"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                continue;
            }
            placeholders.put(rank, found);
        }
        return placeholders;
    }

    /**
     * The catalogued ranks among {@code ranks}: one read per kind present. A stored rank that breaks its own rules is
     * counted at WARN and left out, so it is never sent to the model.
     */
    private Map<PlantRankName, Stored<?>> stored(Set<PlantRankName> ranks, MethodObserver methodObserver) {
        Set<PlantOrderName> orders = new LinkedHashSet<PlantOrderName>();
        Set<PlantFamilyName> families = new LinkedHashSet<PlantFamilyName>();
        Set<PlantGenusName> genera = new LinkedHashSet<PlantGenusName>();
        Set<PlantSpeciesName> species = new LinkedHashSet<PlantSpeciesName>();
        for (PlantRankName rank : ranks) {
            switch (rank) {
                case PlantOrderName order -> orders.add(order);
                case PlantFamilyName family -> families.add(family);
                case PlantGenusName genus -> genera.add(genus);
                case PlantSpeciesName one -> species.add(one);
                default -> {
                }
            }
        }
        Map<PlantRankName, Stored<?>> stored = new LinkedHashMap<PlantRankName, Stored<?>>();
        if (!orders.isEmpty()) {
            plantQuery.orders().findByNameSet(orders).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedOrder")))
                    .forEach(order -> stored.put(order.name(),
                            new Stored<PlantOrder>(NamedValues.value(order.order()), order.description(), NamedValues.value(order.order()),
                                    null, null, null, "order", order::withDescription,
                                    updated -> commands.orders().update(updated))));
        }
        if (!families.isEmpty()) {
            plantQuery.families().findByNameSet(families).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedFamily")))
                    .forEach(family -> stored.put(family.name(),
                            new Stored<PlantFamily>(NamedValues.value(family.family()), family.description(),
                                    StringUtils.capitalize(NamedValues.value(family.orderName())),
                                    NamedValues.value(family.family()), null, null, "family", family::withDescription,
                                    updated -> commands.families().update(updated))));
        }
        if (!genera.isEmpty()) {
            plantQuery.genera().findByNameSet(genera).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedGenus")))
                    .forEach(genus -> stored.put(genus.name(),
                            new Stored<PlantGenus>(NamedValues.value(genus.genus()), genus.description(), null,
                                    NamedValues.value(genus.family()), NamedValues.value(genus.genus()), null, "genus",
                                    genus::withDescription, updated -> commands.genera().update(updated))));
        }
        if (!species.isEmpty()) {
            // a species names its genus by slug and keeps its epithet: its binomial places its page
            plantQuery.species().findByNameSet(species).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedSpecies")))
                    .forEach(one -> {
                        String genus = StringUtils.capitalize(NamedValues.value(one.genusName()));
                        String binomial = genus + " " + NamedValues.value(one.epithet());
                        stored.put(one.name(), new Stored<PlantSpecies>(binomial, one.description(), null, null,
                                genus, binomial, "species", one::withDescription,
                                updated -> commands.species().update(updated)));
                    });
        }
        return stored;
    }

    /**
     * The one lineage the ranks hold between them: Archaeplastida, and the first order, family, genus and binomial any
     * of them names. A family or genus contributes its family's name, and a genus its own, so a genus's family anchors
     * it; a species contributes its genus and its binomial.
     */
    private static EolProposedLineage lineageOf(Map<PlantRankName, Stored<?>> ranks) {
        @Nullable String order = null;
        @Nullable String family = null;
        @Nullable String genus = null;
        @Nullable String species = null;
        for (Stored<?> stored : ranks.values()) {
            order = order != null ? order : stored.order();
            family = family != null ? family : stored.family();
            genus = genus != null ? genus : stored.genus();
            species = species != null ? species : stored.species();
        }
        return new EolProposedLineage(ANCHOR, null, order, family, genus, species);
    }

    /** The counted name of a fallback, by the kind of rank: a few fixed names, never the rank's own. */
    private static String descriptionWritten(PlantRankName rank) {
        return switch (rank) {
            case PlantOrderName order -> "orderDescriptionWritten";
            case PlantFamilyName family -> "familyDescriptionWritten";
            case PlantSpeciesName species -> "speciesDescriptionWritten";
            default -> "genusDescriptionWritten";
        };
    }
}
