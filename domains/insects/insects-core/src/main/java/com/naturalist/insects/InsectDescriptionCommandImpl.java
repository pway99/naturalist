package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.EntityName;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Describes the orders, families, genera and species that still hold the placeholder: reads the ranks (one read per
 * kind), keeps the placeholders, has {@link InsectRankDescriber} write every description from EOL's facts for the
 * ranks' pages, found by placing the one lineage the ranks hold between them (Animalia, Insecta, an order, a family, a
 * genus, a binomial),
 * outside any transaction as it calls a model; then saves each real description with its features in one
 * {@link InsectRankDescriptionTransaction} per rank, and cites the facts it states. A rank gone from the catalogue or
 * no longer the placeholder is skipped and counted at INFO ({@code rankCatalogued}, {@code isPlaceholder}); a stored
 * rank that breaks its own rules is skipped and counted at WARN before its model call; a rank the writer fell
 * back on keeps the placeholder, cites nothing and is counted at WARN. A rank whose write fails is noticed and keeps
 * the placeholder, and the next rank is still written. None of those throws: the work runs in the background and has
 * no caller to answer. The identification receivers never queue a species (they describe it inline); a species
 * arrives only from the admin's Redescribe button.
 *
 * <p>Each rank is saved with the EOL page its lineage step placed it on; a page another catalogued rank already holds is
 * counted at WARN ({@code pageHeldByAnotherRank}) and left off, so the description still lands.
 */
@DomainService
class InsectDescriptionCommandImpl implements InsectCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(InsectDescriptionCommandImpl.class);

    /** The kingdom and class every insect rank sits in, which EOL's placement uses to tell homonyms apart. */
    private static final String KINGDOM = "Animalia";

    private static final String INSECTA = "Insecta";

    /**
     * What the catalogue holds of a rank: its name for the writer, its description, the names it contributes to the
     * lineage, and the write of a new description with its features and its EOL page.
     */
    private record Stored(String displayName, Description description, @Nullable String order, @Nullable String family,
                          @Nullable String genus, @Nullable String species, Described described) {
    }

    /** The rank's write: a new description, its features, and its EOL page (none keeps the page it holds). */
    @FunctionalInterface
    private interface Described {
        DescribedInsectRank apply(Description description, List<String> features, @Nullable EolPageId page);
    }

    private final InsectRankDescriber describer;
    private final InsectQuery insectQuery;
    private final InsectRankDescriptionTransaction transaction;

    InsectDescriptionCommandImpl(InsectRankDescriber describer, InsectQuery insectQuery,
                                 InsectRankDescriptionTransaction transaction) {
        Objects.requireNonNull(describer, "describer");
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(transaction, "transaction");
        this.describer = describer;
        this.insectQuery = insectQuery;
        this.transaction = transaction;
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
                            || rank instanceof InsectGenusName || rank instanceof InsectSpeciesName,
                            "rankDescribable"))
                    .throwWhenInvalid();
        }
        if (ranks.isEmpty()) {
            return;
        }

        Map<InsectRankName, Stored> placeholders = placeholders(ranks, stored(ranks, methodObserver), methodObserver);
        if (placeholders.isEmpty()) {
            return;
        }

        Map<InsectRankName, String> names = new LinkedHashMap<InsectRankName, String>();
        placeholders.forEach((rank, found) -> names.put(rank, found.displayName()));
        Map<InsectRankName, InsectRankDescriber.DescribedRank> described =
                describer.describe(names, lineageOf(placeholders), null);
        Map<InsectRankName, EolPageId> pages = pagesToWrite(described, methodObserver);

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
            DescribedInsectRank describedRank = entry.getValue().described()
                    .apply(result.written().description(), featureValues(result.written().features()), pages.get(rank));
            // a rank the write would refuse keeps the placeholder, counted at WARN; the batch goes on
            if (methodObserver.state(s -> s
                    .aggregate(describedRank, "describedRank"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            try {
                transaction.execute(describedRank);
            } catch (RuntimeException e) {
                // the rank's write rolled back, so it keeps the placeholder; the batch goes on to the next rank
                methodObserver.noticeError("sqlUpdateRank", e, Handling.SWALLOWED);
                continue;
            }
            // Cited after the description is saved: a citation never describes text that was not kept.
            describer.cite(rank, result.citations());
        }
    }

    /**
     * The EOL page each written rank is saved with: the page its lineage step placed it on, read with one batched read
     * of which ranks already hold those pages. A page another catalogued rank holds is our own data out of step: counted
     * at WARN ({@code pageHeldByAnotherRank}), and the rank is saved without it, so its description still lands.
     */
    private Map<InsectRankName, EolPageId> pagesToWrite(Map<InsectRankName, InsectRankDescriber.DescribedRank> described,
                                                        MethodObserver methodObserver) {
        Map<InsectRankName, EolPageId> pages = new LinkedHashMap<InsectRankName, EolPageId>();
        described.forEach((rank, result) -> {
            if (result.page() != null && !Boolean.TRUE.equals(result.written().fallback())) {
                pages.put(rank, result.page());
            }
        });
        if (pages.isEmpty()) {
            return pages;
        }
        Map<EolPageId, InsectRankName> holders =
                insectQuery.eolPages().ranksOnPages(new LinkedHashSet<EolPageId>(pages.values()));
        Map<InsectRankName, EolPageId> free = new LinkedHashMap<InsectRankName, EolPageId>();
        pages.forEach((rank, page) -> {
            InsectRankName holder = holders.get(page);
            if (!methodObserver.state(s -> s
                    .isTrue(holder == null || holder.equals(rank), "pageHeldByAnotherRank"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                free.put(rank, page);
            }
        });
        return free;
    }

    /**
     * The ranks of {@code ranks} that {@code stored} holds with the placeholder, in {@code ranks}' order; a rank not
     * catalogued, or no longer the placeholder, is counted at INFO.
     */
    private static Map<InsectRankName, Stored> placeholders(Set<InsectRankName> ranks, Map<InsectRankName, Stored> stored,
                                                            MethodObserver methodObserver) {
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
        return placeholders;
    }

    /**
     * The catalogued ranks among {@code ranks}: one read per kind present. A stored rank that breaks its own rules is
     * counted at WARN and left out, so it is never sent to the model.
     */
    private Map<InsectRankName, Stored> stored(Set<InsectRankName> ranks, MethodObserver methodObserver) {
        Set<InsectOrderName> orders = new LinkedHashSet<InsectOrderName>();
        Set<InsectFamilyName> families = new LinkedHashSet<InsectFamilyName>();
        Set<InsectGenusName> genera = new LinkedHashSet<InsectGenusName>();
        Set<InsectSpeciesName> species = new LinkedHashSet<InsectSpeciesName>();
        for (InsectRankName rank : ranks) {
            switch (rank) {
                case InsectOrderName order -> orders.add(order);
                case InsectFamilyName family -> families.add(family);
                case InsectGenusName genus -> genera.add(genus);
                case InsectSpeciesName one -> species.add(one);
                default -> {
                }
            }
        }
        Map<InsectRankName, Stored> stored = new LinkedHashMap<InsectRankName, Stored>();
        if (!orders.isEmpty()) {
            insectQuery.orders().findByNameSet(orders).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, info) -> s.namedEntity(info, "orderInfo")))
                    .forEach(info -> stored.put(info.name(), new Stored(info.displayName(), info.description(),
                            NamedValues.value(info.order()), null, null, null,
                            (description, features, page) -> DescribedInsectRank.of(info.withDescription(description)
                                    .withEolPage(page == null ? info.eolPage() : page), features))));
        }
        if (!families.isEmpty()) {
            insectQuery.families().findByNameSet(families).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, info) -> s.namedEntity(info, "familyInfo")))
                    .forEach(info -> stored.put(info.name(), new Stored(info.displayName(), info.description(),
                            scientific(info.orderName()), NamedValues.value(info.family()), null, null,
                            (description, features, page) -> DescribedInsectRank.of(info.withDescription(description)
                                    .withEolPage(page == null ? info.eolPage() : page), features))));
        }
        if (!genera.isEmpty()) {
            insectQuery.genera().findByNameSet(genera).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, info) -> s.namedEntity(info, "genusInfo")))
                    .forEach(info -> stored.put(info.name(), new Stored(info.displayName(), info.description(), null,
                            scientific(info.familyName()), NamedValues.value(info.genus()), null,
                            (description, features, page) -> DescribedInsectRank.of(info.withDescription(description)
                                    .withEolPage(page == null ? info.eolPage() : page), features))));
        }
        if (!species.isEmpty()) {
            // a species names its genus by slug and keeps its epithet: its binomial places its page
            insectQuery.species().findByNameSet(species).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, info) -> s.namedEntity(info, "speciesInfo")))
                    .forEach(info -> stored.put(info.name(), new Stored(info.displayName(), info.description(), null,
                            null, scientific(info.genusName()),
                            scientific(info.genusName()) + " " + NamedValues.value(info.epithet()),
                            (description, features, page) -> DescribedInsectRank.of(info.withDescription(description)
                                    .withEolPage(page == null ? info.eolPage() : page), features))));
        }
        return stored;
    }

    /** The writer's features as the catalogue keeps them: trimmed, lowercased, blanks and repeats dropped, in order. */
    private static List<String> featureValues(@Nullable List<String> features) {
        if (features == null) {
            return List.of();
        }
        Set<String> values = new LinkedHashSet<String>();
        for (String feature : features) {
            if (feature != null && !feature.isBlank()) {
                values.add(feature.trim().toLowerCase());
            }
        }
        return List.copyOf(values);
    }

    /**
     * The one lineage the ranks hold between them: Animalia, Insecta, and the first order, family, genus and binomial
     * any of them names.
     */
    private static EolProposedLineage lineageOf(Map<InsectRankName, Stored> ranks) {
        @Nullable String order = null;
        @Nullable String family = null;
        @Nullable String genus = null;
        @Nullable String species = null;
        for (Stored stored : ranks.values()) {
            order = order != null ? order : stored.order();
            family = family != null ? family : stored.family();
            genus = genus != null ? genus : stored.genus();
            species = species != null ? species : stored.species();
        }
        return new EolProposedLineage(KINGDOM, INSECTA, order, family, genus, species);
    }

    /** A rank's scientific name from its slug: an order's, family's or genus's slug is its one-word name. */
    private static String scientific(EntityName slug) {
        return StringUtils.capitalize(NamedValues.value(slug));
    }

    /** The counted name of a fallback, by the kind of rank: a few fixed names, never the rank's own. */
    private static String descriptionWritten(InsectRankName rank) {
        return switch (rank) {
            case InsectOrderName order -> "orderDescriptionWritten";
            case InsectFamilyName family -> "familyDescriptionWritten";
            case InsectSpeciesName species -> "speciesDescriptionWritten";
            default -> "genusDescriptionWritten";
        };
    }
}
