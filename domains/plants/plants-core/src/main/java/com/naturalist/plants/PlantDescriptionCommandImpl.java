package com.naturalist.plants;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.infrastructure.DomainService;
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
import java.util.function.BiConsumer;

/**
 * Describes the orders, families and genera that still hold the placeholder: reads the ranks (one read per kind),
 * keeps the placeholders, has {@link PlantRankDescriber} write every description from EOL's facts for the ranks'
 * pages, found by placing the one lineage the ranks hold between them (Archaeplastida, an order, a family, a genus),
 * outside any transaction as it calls a model; then saves each real description and cites the facts it states. A rank
 * gone from the catalogue or no longer the placeholder is skipped and counted at INFO ({@code rankCatalogued},
 * {@code isPlaceholder}); a rank the writer fell back on keeps the placeholder, cites nothing and is counted at WARN.
 * None of those throws: the work runs in the background and has no caller to answer. Plants keeps no features, so only
 * descriptions and citations are written.
 */
@DomainService
class PlantDescriptionCommandImpl implements PlantCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(PlantDescriptionCommandImpl.class);

    /** The kingdom every plant rank sits in, which EOL's placement uses to tell homonyms apart. */
    private static final String ANCHOR = "Archaeplastida";

    /**
     * What the catalogue holds of a rank that still has the placeholder: its name for the writer, the names it
     * contributes to the lineage, and how to save a new description.
     */
    private record Stored(String displayName, Description description, @Nullable String order, @Nullable String family,
                          @Nullable String genus, BiConsumer<Description, MethodObserver> save) {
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
                            || rank instanceof PlantGenusName, "rankDescribable"))
                    .throwWhenInvalid();
        }
        if (ranks.isEmpty()) {
            return;
        }

        Map<PlantRankName, Stored> stored = stored(ranks);
        Map<PlantRankName, Stored> placeholders = new LinkedHashMap<PlantRankName, Stored>();
        for (PlantRankName rank : ranks) {
            Stored found = stored.get(rank);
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
        if (placeholders.isEmpty()) {
            return;
        }

        Map<PlantRankName, String> names = new LinkedHashMap<PlantRankName, String>();
        placeholders.forEach((rank, found) -> names.put(rank, found.displayName()));
        Map<PlantRankName, PlantRankDescriber.DescribedRank> described =
                describer.describe(names, lineageOf(placeholders), null);

        for (Map.Entry<PlantRankName, Stored> entry : placeholders.entrySet()) {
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
            entry.getValue().save().accept(result.written().description(), methodObserver);
            // Cited after the description is saved: a citation never describes text that was not kept.
            describer.cite(rank, result.citations());
        }
    }

    /** The catalogued ranks among {@code ranks}: one read per kind present. */
    private Map<PlantRankName, Stored> stored(Set<PlantRankName> ranks) {
        Set<PlantOrderName> orders = new LinkedHashSet<PlantOrderName>();
        Set<PlantFamilyName> families = new LinkedHashSet<PlantFamilyName>();
        Set<PlantGenusName> genera = new LinkedHashSet<PlantGenusName>();
        for (PlantRankName rank : ranks) {
            switch (rank) {
                case PlantOrderName order -> orders.add(order);
                case PlantFamilyName family -> families.add(family);
                case PlantGenusName genus -> genera.add(genus);
                default -> {
                }
            }
        }
        Map<PlantRankName, Stored> stored = new LinkedHashMap<PlantRankName, Stored>();
        if (!orders.isEmpty()) {
            plantQuery.orders().findByNameSet(orders).stream().forEach(order -> stored.put(order.name(),
                    new Stored(NamedValues.value(order.order()), order.description(), NamedValues.value(order.order()),
                            null, null, (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                PlantOrder updated = order.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "order")).throwWhenInvalid();
                                commands.orders().update(updated);
                            })));
        }
        if (!families.isEmpty()) {
            plantQuery.families().findByNameSet(families).stream().forEach(family -> stored.put(family.name(),
                    new Stored(NamedValues.value(family.family()), family.description(),
                            StringUtils.capitalize(NamedValues.value(family.orderName())),
                            NamedValues.value(family.family()), null, (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                PlantFamily updated = family.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "family")).throwWhenInvalid();
                                commands.families().update(updated);
                            })));
        }
        if (!genera.isEmpty()) {
            plantQuery.genera().findByNameSet(genera).stream().forEach(genus -> stored.put(genus.name(),
                    new Stored(NamedValues.value(genus.genus()), genus.description(), null,
                            NamedValues.value(genus.family()), NamedValues.value(genus.genus()),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                PlantGenus updated = genus.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "genus")).throwWhenInvalid();
                                commands.genera().update(updated);
                            })));
        }
        return stored;
    }

    /**
     * The one lineage the ranks hold between them: Archaeplastida, and the first order, family and genus any of them
     * names. A family or genus contributes its family's name, and a genus its own, so a genus's family anchors it.
     */
    private static EolProposedLineage lineageOf(Map<PlantRankName, Stored> ranks) {
        @Nullable String order = null;
        @Nullable String family = null;
        @Nullable String genus = null;
        for (Stored stored : ranks.values()) {
            order = order != null ? order : stored.order();
            family = family != null ? family : stored.family();
            genus = genus != null ? genus : stored.genus();
        }
        return new EolProposedLineage(ANCHOR, null, order, family, genus, null);
    }

    /** The counted name of a fallback, by the kind of rank: a few fixed names, never the rank's own. */
    private static String descriptionWritten(PlantRankName rank) {
        return switch (rank) {
            case PlantOrderName order -> "orderDescriptionWritten";
            case PlantFamilyName family -> "familyDescriptionWritten";
            default -> "genusDescriptionWritten";
        };
    }
}
