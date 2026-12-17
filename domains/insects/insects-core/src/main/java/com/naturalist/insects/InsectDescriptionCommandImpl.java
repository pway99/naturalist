package com.naturalist.insects;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Describes the orders, families and genera that still hold the placeholder: reads the ranks (one read per kind),
 * keeps the placeholders, has {@link InsectRankDescriber} write every description from EOL's facts for the ranks'
 * pages, found by placing the one lineage the ranks hold between them (Insecta, an order, a family, a genus),
 * outside any transaction as it calls a model; then saves each real description with its features and cites the
 * facts it states. A rank gone from the catalogue or no longer the placeholder is skipped and counted at INFO
 * ({@code rankCatalogued}, {@code isPlaceholder}); a rank the writer fell back on keeps the placeholder, cites
 * nothing and is counted at WARN. None of those throws: the work runs in the background and has no caller to answer.
 */
@DomainService
class InsectDescriptionCommandImpl implements InsectCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(InsectDescriptionCommandImpl.class);

    /** The class every insect rank sits in, which EOL's placement uses to tell homonyms apart. */
    private static final String INSECTA = "Insecta";

    /**
     * What the catalogue holds of a rank that still has the placeholder: its name for the writer, the names it
     * contributes to the lineage, and how to save a new description.
     */
    private record Stored(String displayName, Description description, @Nullable String order, @Nullable String family, @Nullable String genus,
                          BiConsumer<Description, MethodObserver> save) {
    }

    private final InsectRankDescriber describer;
    private final InsectQuery insectQuery;
    private final InsectEntityCommands commands;

    InsectDescriptionCommandImpl(InsectRankDescriber describer, InsectQuery insectQuery,
                                 InsectEntityCommands commands) {
        Objects.requireNonNull(describer, "describer");
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(commands, "commands");
        this.describer = describer;
        this.insectQuery = insectQuery;
        this.commands = commands;
    }

    @Override
    public void describe(Set<InsectRankName> ranks) {
        MethodObserver methodObserver = observer.forMethod("describe");
        methodObserver.arguments(i -> i
                .notNull(ranks, "ranks"))
                .throwWhenInvalid();
        for (InsectRankName rank : ranks) {
            methodObserver.arguments(i -> i
                    .observable(rank, "ranks")
                    .isTrue(rank instanceof InsectOrderName || rank instanceof InsectFamilyName
                            || rank instanceof InsectGenusName, "rankDescribable"))
                    .throwWhenInvalid();
        }
        if (ranks.isEmpty()) {
            return;
        }

        Map<InsectRankName, Stored> stored = stored(ranks);
        Map<InsectRankName, Stored> placeholders = new LinkedHashMap<InsectRankName, Stored>();
        for (InsectRankName rank : ranks) {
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

        Map<InsectRankName, String> names = new LinkedHashMap<InsectRankName, String>();
        placeholders.forEach((rank, found) -> names.put(rank, found.displayName()));
        Map<InsectRankName, InsectRankDescriber.DescribedRank> described =
                describer.describe(names, lineageOf(placeholders), null);

        for (Map.Entry<InsectRankName, Stored> entry : placeholders.entrySet()) {
            InsectRankName rank = entry.getKey();
            InsectRankDescriber.DescribedRank result = described.get(rank);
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
            saveFeatures(methodObserver, rank, result.written().features());
            // Cited after the description is saved: a citation never describes text that was not kept.
            describer.cite(rank, result.citations());
        }
    }

    /** The catalogued ranks among {@code ranks}: one read per kind present. */
    private Map<InsectRankName, Stored> stored(Set<InsectRankName> ranks) {
        Set<InsectOrderName> orders = new LinkedHashSet<InsectOrderName>();
        Set<InsectFamilyName> families = new LinkedHashSet<InsectFamilyName>();
        Set<InsectGenusName> genera = new LinkedHashSet<InsectGenusName>();
        for (InsectRankName rank : ranks) {
            switch (rank) {
                case InsectOrderName order -> orders.add(order);
                case InsectFamilyName family -> families.add(family);
                case InsectGenusName genus -> genera.add(genus);
                default -> {
                }
            }
        }
        Map<InsectRankName, Stored> stored = new LinkedHashMap<InsectRankName, Stored>();
        if (!orders.isEmpty()) {
            insectQuery.orders().findByNameSet(orders).stream().forEach(info -> stored.put(info.name(),
                    new Stored(info.displayName(), info.description(), NamedValues.value(info.order()), null, null,
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectOrderInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "orderInfo")).throwWhenInvalid();
                                commands.orders().update(updated);
                            })));
        }
        if (!families.isEmpty()) {
            insectQuery.families().findByNameSet(families).stream().forEach(info -> stored.put(info.name(),
                    new Stored(info.displayName(), info.description(), scientific(info.orderName()), NamedValues.value(info.family()),
                            null, (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectFamilyInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "familyInfo")).throwWhenInvalid();
                                commands.families().update(updated);
                            })));
        }
        if (!genera.isEmpty()) {
            insectQuery.genera().findByNameSet(genera).stream().forEach(info -> stored.put(info.name(),
                    new Stored(info.displayName(), info.description(), null, scientific(info.familyName()), NamedValues.value(info.genus()),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectGenusInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "genusInfo")).throwWhenInvalid();
                                commands.genera().update(updated);
                            })));
        }
        return stored;
    }

    /**
     * Saves the writer's features for {@code rank}, in the writer's order: a value the catalogue already holds is
     * reused (save, not insert, as identification does), and the rank is assigned each in turn.
     */
    private void saveFeatures(MethodObserver methodObserver, InsectRankName rank, @Nullable List<String> features) {
        if (features == null) {
            return;
        }
        Set<String> values = new LinkedHashSet<String>();
        for (String feature : features) {
            if (feature != null && !feature.isBlank()) {
                values.add(feature.trim().toLowerCase());
            }
        }
        int ordinal = 0;
        for (String value : values) {
            InsectFeature feature = InsectFeature.of(InsectFeatureId.create(), value);
            methodObserver.state(s -> s.namedEntity(feature, "feature")).throwWhenInvalid();
            InsectFeature persisted = commands.features().save(feature);
            OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> assignment =
                    OrganismFeatureAssignment.of(InsectFeatureAssignmentId.create(), persisted.id(), rank, ordinal++);
            methodObserver.state(s -> s.namedEntity(assignment, "featureAssignment")).throwWhenInvalid();
            commands.featureAssignments().save(assignment);
        }
    }

    /**
     * The one lineage the ranks hold between them: Insecta, and the first order, family and genus any of them names.
     */
    private static EolProposedLineage lineageOf(Map<InsectRankName, Stored> ranks) {
        @Nullable String order = null;
        @Nullable String family = null;
        @Nullable String genus = null;
        for (Stored stored : ranks.values()) {
            order = order != null ? order : stored.order();
            family = family != null ? family : stored.family();
            genus = genus != null ? genus : stored.genus();
        }
        return new EolProposedLineage(null, INSECTA, order, family, genus, null);
    }

    /** A rank's scientific name from its slug: an order's or family's slug is its one-word name, lowercased. */
    private static String scientific(EntityName slug) {
        return StringUtils.capitalize(NamedValues.value(slug));
    }

    /** The counted name of a fallback, by the kind of rank: a few fixed names, never the rank's own. */
    private static String descriptionWritten(InsectRankName rank) {
        return switch (rank) {
            case InsectOrderName order -> "orderDescriptionWritten";
            case InsectFamilyName family -> "familyDescriptionWritten";
            default -> "genusDescriptionWritten";
        };
    }
}
