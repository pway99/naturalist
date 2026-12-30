package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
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
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * Describes the orders, families, genera and species that still hold the placeholder: reads the ranks (one read per
 * kind), keeps the placeholders, has {@link VertebrateRankDescriber} write every description from EOL's facts for the
 * ranks' pages, found by placing the one lineage the ranks hold between them (Reptilia, an order, a family, a
 * genus, a binomial), outside any transaction as it calls a model; then saves each real description and cites the
 * facts it states. A rank gone from the catalogue or no longer the placeholder is skipped and counted at INFO
 * ({@code rankCatalogued}, {@code isPlaceholder}); a stored rank that breaks its own rules is skipped and counted at
 * WARN before its model call; a rank the writer fell back on keeps the placeholder, cites nothing and is counted at
 * WARN. A rank whose save fails is noticed and keeps the placeholder, and the next rank is still saved. None of
 * those throws: the work runs in the background and has no caller to answer. The vertebrates keep no features, so only
 * descriptions and citations are written. The receiver queues the identified species with the ranks above
 * it; the admin's Redescribe button queues one rank.
 *
 * <p>Each rank is saved with the EOL page its lineage step placed it on; a page another catalogued rank already holds is
 * counted at WARN ({@code pageHeldByAnotherRank}) and left off, so the description still lands.
 */
@DomainService
class VertebrateDescriptionCommandImpl implements VertebrateCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(VertebrateDescriptionCommandImpl.class);

    /** The kingdom every vertebrate rank sits in, which EOL's placement uses to tell homonyms apart. */
    private static final String KINGDOM = "Animalia";

    /**
     * The group every catalogued rank sits in: EOL keeps the birds under Reptilia and gives it no rank, so it agrees
     * with a bird's lineage as with a snake's.
     */
    private static final String ANCHOR = "Reptilia";

    /**
     * What the catalogue holds of a rank that still has the placeholder: its name for the writer, the names it
     * contributes to the lineage, the counted name of its kind, how to build its record with a new description and
     * its EOL page (none keeps the page it holds), and how to store that record.
     */
    private record Stored<R extends NamedEntity<?>>(String displayName, Description description, @Nullable String order,
                                                    @Nullable String family, @Nullable String genus,
                                                    @Nullable String species, String kind,
                                                    BiFunction<Description, @Nullable EolPageId, R> build, Consumer<R> update) {
    }

    private final VertebrateRankDescriber describer;
    private final VertebrateQuery vertebrateQuery;
    private final VertebrateEntityCommands commands;

    VertebrateDescriptionCommandImpl(VertebrateRankDescriber describer, VertebrateQuery vertebrateQuery, VertebrateEntityCommands commands) {
        this.describer = describer;
        this.vertebrateQuery = vertebrateQuery;
        this.commands = commands;
    }

    @Override
    public void describe(Set<VertebrateRankName> ranks) {
        MethodObserver methodObserver = observer.forMethod("describe");
        methodObserver.arguments(i -> i
                .notNull(ranks, "ranks"))
                .throwWhenInvalid();
        for (VertebrateRankName rank : ranks) {
            methodObserver.arguments(i -> i
                    .observable(rank, "ranks")
                    .isTrue(rank instanceof VertebrateOrderName || rank instanceof VertebrateFamilyName
                            || rank instanceof VertebrateGenusName || rank instanceof VertebrateSpeciesName,
                            "rankDescribable"))
                    .throwWhenInvalid();
        }
        if (ranks.isEmpty()) {
            return;
        }

        Map<VertebrateRankName, Stored<?>> placeholders = placeholders(ranks, stored(ranks, methodObserver), methodObserver);
        if (placeholders.isEmpty()) {
            return;
        }

        Map<VertebrateRankName, String> names = new LinkedHashMap<VertebrateRankName, String>();
        placeholders.forEach((rank, found) -> names.put(rank, found.displayName()));
        Map<VertebrateRankName, VertebrateRankDescriber.CitedDescription> described =
                describer.describe(names, lineageOf(placeholders), null);
        Map<VertebrateRankName, EolPageId> pages = pagesToWrite(described, methodObserver);

        for (Map.Entry<VertebrateRankName, Stored<?>> entry : placeholders.entrySet()) {
            VertebrateRankName rank = entry.getKey();
            VertebrateRankDescriber.CitedDescription result = described.get(rank);
            // The placeholder states no fact and is no description: the rank keeps it, counted at WARN under the
            // kind of rank.
            if (methodObserver.state(s -> s
                    .isTrue(result != null && !Boolean.TRUE.equals(result.written().fallback()),
                            descriptionWritten(rank)))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            if (!save(entry.getValue(), result.written().description(), pages.get(rank), methodObserver)) {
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
    private Map<VertebrateRankName, EolPageId> pagesToWrite(Map<VertebrateRankName, VertebrateRankDescriber.CitedDescription> described,
                                                            MethodObserver methodObserver) {
        Map<VertebrateRankName, EolPageId> pages = new LinkedHashMap<VertebrateRankName, EolPageId>();
        described.forEach((rank, result) -> {
            if (result.page() != null && !Boolean.TRUE.equals(result.written().fallback())) {
                pages.put(rank, result.page());
            }
        });
        if (pages.isEmpty()) {
            return pages;
        }
        Map<EolPageId, VertebrateRankName> holders = vertebrateQuery.eolPages().ranksOnPages(new LinkedHashSet<EolPageId>(pages.values()));
        Map<VertebrateRankName, EolPageId> free = new LinkedHashMap<VertebrateRankName, EolPageId>();
        pages.forEach((rank, page) -> {
            VertebrateRankName holder = holders.get(page);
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
     * Stores {@code stored}'s rank with {@code description} and {@code page} (none keeps the page it holds); true when
     * it was stored. The record is built and observed
     * first: one that breaks its rules is counted at WARN under its kind and never stored. A store that fails is
     * noticed, and the rank keeps the placeholder; the batch goes on to the next rank either way.
     */
    private static <R extends NamedEntity<?>> boolean save(Stored<R> stored, Description description,
                                                           @Nullable EolPageId page, MethodObserver methodObserver) {
        R updated = stored.build().apply(description, page);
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
    private static Map<VertebrateRankName, Stored<?>> placeholders(Set<VertebrateRankName> ranks, Map<VertebrateRankName, Stored<?>> stored,
                                                                   MethodObserver methodObserver) {
        Map<VertebrateRankName, Stored<?>> placeholders = new LinkedHashMap<VertebrateRankName, Stored<?>>();
        for (VertebrateRankName rank : ranks) {
            Stored<?> found = stored.get(rank);
            if (methodObserver.state(s -> s
                    .notNull(found, "rankCatalogued"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                continue;
            }
            if (methodObserver.state(s -> s
                    .isTrue(found.description().isPlaceholderText(), "isPlaceholder"))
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
    private Map<VertebrateRankName, Stored<?>> stored(Set<VertebrateRankName> ranks, MethodObserver methodObserver) {
        Set<VertebrateOrderName> orders = new LinkedHashSet<VertebrateOrderName>();
        Set<VertebrateFamilyName> families = new LinkedHashSet<VertebrateFamilyName>();
        Set<VertebrateGenusName> genera = new LinkedHashSet<VertebrateGenusName>();
        Set<VertebrateSpeciesName> species = new LinkedHashSet<VertebrateSpeciesName>();
        for (VertebrateRankName rank : ranks) {
            switch (rank) {
                case VertebrateOrderName order -> orders.add(order);
                case VertebrateFamilyName family -> families.add(family);
                case VertebrateGenusName genus -> genera.add(genus);
                case VertebrateSpeciesName one -> species.add(one);
                default -> {
                }
            }
        }
        Map<VertebrateRankName, Stored<?>> stored = new LinkedHashMap<VertebrateRankName, Stored<?>>();
        if (!orders.isEmpty()) {
            vertebrateQuery.orders().findByNameSet(orders).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedOrder")))
                    .forEach(order -> stored.put(order.name(),
                            new Stored<VertebrateOrder>(NamedValues.value(order.order()), order.description(), NamedValues.value(order.order()),
                                    null, null, null, "order", (description, page) -> order.withDescription(description)
                                            .withEolPage(page == null ? order.eolPage() : page),
                                    commands.orders()::update)));
        }
        if (!families.isEmpty()) {
            vertebrateQuery.families().findByNameSet(families).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedFamily")))
                    .forEach(family -> stored.put(family.name(),
                            new Stored<VertebrateFamily>(NamedValues.value(family.family()), family.description(),
                                    StringUtils.capitalize(NamedValues.value(family.orderName())),
                                    NamedValues.value(family.family()), null, null, "family", (description, page) -> family.withDescription(description)
                                            .withEolPage(page == null ? family.eolPage() : page),
                                    commands.families()::update)));
        }
        if (!genera.isEmpty()) {
            vertebrateQuery.genera().findByNameSet(genera).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedGenus")))
                    .forEach(genus -> stored.put(genus.name(),
                            new Stored<VertebrateGenus>(NamedValues.value(genus.genus()), genus.description(), null,
                                    NamedValues.value(genus.family()), NamedValues.value(genus.genus()), null, "genus",
                                    (description, page) -> genus.withDescription(description)
                                            .withEolPage(page == null ? genus.eolPage() : page), commands.genera()::update)));
        }
        if (!species.isEmpty()) {
            // a species names its genus by slug and keeps its epithet: its binomial places its page
            vertebrateQuery.species().findByNameSet(species).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedSpecies")))
                    .forEach(one -> {
                        String genus = StringUtils.capitalize(NamedValues.value(one.genusName()));
                        String binomial = genus + " " + NamedValues.value(one.epithet());
                        stored.put(one.name(), new Stored<VertebrateSpecies>(binomial, one.description(), null, null,
                                genus, binomial, "species", (description, page) -> one.withDescription(description)
                                        .withEolPage(page == null ? one.eolPage() : page),
                                commands.species()::update));
                    });
        }
        return stored;
    }

    /**
     * The one lineage the ranks hold between them: Reptilia, and the first order, family, genus and binomial any
     * of them names. A family or genus contributes its family's name, and a genus its own, so a genus's family anchors
     * it; a species contributes its genus and its binomial.
     */
    private static EolProposedLineage lineageOf(Map<VertebrateRankName, Stored<?>> ranks) {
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
        return new EolProposedLineage(KINGDOM, ANCHOR, order, family, genus, species);
    }

    /** The counted name of a fallback, by the kind of rank: a few fixed names, never the rank's own. */
    private static String descriptionWritten(VertebrateRankName rank) {
        return switch (rank) {
            case VertebrateOrderName order -> "orderDescriptionWritten";
            case VertebrateFamilyName family -> "familyDescriptionWritten";
            case VertebrateSpeciesName species -> "speciesDescriptionWritten";
            default -> "genusDescriptionWritten";
        };
    }
}
