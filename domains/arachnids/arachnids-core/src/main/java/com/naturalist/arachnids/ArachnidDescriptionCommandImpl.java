package com.naturalist.arachnids;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.data.SuppressRepeatedSelect;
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
import java.util.function.BiConsumer;

/**
 * Describes the orders, families and genera that still hold the placeholder: reads the ranks (one read per kind),
 * keeps the placeholders, has {@link ArachnidRankDescriber} write every description from EOL's facts for the ranks'
 * pages, found by placing the one lineage the ranks hold between them (Arachnida, an order, a family, a genus),
 * outside any transaction as it calls a model; then reads the ranks again (one read per kind), saves each real
 * description and cites the facts it states. A rank gone from the catalogue or no longer the placeholder, before the
 * model call or after it (a hand edit meanwhile is never overwritten), is skipped and counted at INFO
 * ({@code rankCatalogued}, {@code isPlaceholder}); a stored rank that breaks its own rules is skipped and counted at
 * WARN before its model call; a rank the writer fell back on keeps the placeholder, cites nothing and is counted at
 * WARN. A rank whose save fails is noticed and keeps the placeholder, and the next rank is still saved. None of those
 * throws: the work runs in the background and has no caller to answer. Arachnids keeps no features, so only
 * descriptions and citations are written.
 */
@DomainService
class ArachnidDescriptionCommandImpl implements ArachnidCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(ArachnidDescriptionCommandImpl.class);

    /** The kingdom every arachnid rank sits in, which EOL's placement uses to tell homonyms apart. */
    private static final String KINGDOM = "Animalia";

    /** The class every arachnid rank sits in. */
    private static final String ANCHOR = "Arachnida";

    /**
     * What the catalogue holds of a rank that still has the placeholder: its name for the writer, the names it
     * contributes to the lineage, and how to save a new description.
     */
    private record Stored(String displayName, Description description, @Nullable String order, @Nullable String family,
                          @Nullable String genus, BiConsumer<Description, MethodObserver> save) {
    }

    private final ArachnidRankDescriber describer;
    private final ArachnidQuery arachnidQuery;
    private final ArachnidEntityCommands commands;

    ArachnidDescriptionCommandImpl(ArachnidRankDescriber describer, ArachnidQuery arachnidQuery, ArachnidEntityCommands commands) {
        Objects.requireNonNull(describer, "describer");
        Objects.requireNonNull(arachnidQuery, "arachnidQuery");
        Objects.requireNonNull(commands, "commands");
        this.describer = describer;
        this.arachnidQuery = arachnidQuery;
        this.commands = commands;
    }

    @Override
    public void describe(Set<ArachnidRankName> ranks) {
        MethodObserver methodObserver = observer.forMethod("describe");
        methodObserver.arguments(i -> i
                .notNull(ranks, "ranks"))
                .throwWhenInvalid();
        for (ArachnidRankName rank : ranks) {
            methodObserver.arguments(i -> i
                    .observable(rank, "ranks")
                    .isTrue(rank instanceof ArachnidOrderName || rank instanceof ArachnidFamilyName
                            || rank instanceof ArachnidGenusName, "rankDescribable"))
                    .throwWhenInvalid();
        }
        if (ranks.isEmpty()) {
            return;
        }

        Map<ArachnidRankName, Stored> placeholders = placeholders(ranks, stored(ranks, methodObserver), methodObserver);
        if (placeholders.isEmpty()) {
            return;
        }

        Map<ArachnidRankName, String> names = new LinkedHashMap<ArachnidRankName, String>();
        placeholders.forEach((rank, found) -> names.put(rank, found.displayName()));
        Map<ArachnidRankName, ArachnidRankDescriber.DescribedRank> described =
                describer.describe(names, lineageOf(placeholders), null);

        // read again after the model call: a rank edited or removed meanwhile is skipped, never overwritten
        Map<ArachnidRankName, Stored> current =
                placeholders(placeholders.keySet(), storedAgain(placeholders.keySet(), methodObserver), methodObserver);
        for (Map.Entry<ArachnidRankName, Stored> entry : current.entrySet()) {
            ArachnidRankName rank = entry.getKey();
            ArachnidRankDescriber.DescribedRank result = described.get(rank);
            // The placeholder states no fact and is no description: the rank keeps it, counted at WARN under the
            // kind of rank.
            if (methodObserver.state(s -> s
                    .isTrue(result != null && !Boolean.TRUE.equals(result.written().fallback()),
                            descriptionWritten(rank)))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            try {
                entry.getValue().save().accept(result.written().description(), methodObserver);
            } catch (RuntimeException e) {
                // the rank keeps the placeholder; the batch goes on to the next rank
                methodObserver.noticeError("sqlUpdateRank", e, Handling.SWALLOWED);
                continue;
            }
            // Cited after the description is saved: a citation never describes text that was not kept.
            describer.cite(rank, result.citations());
        }
    }

    /**
     * The ranks of {@code ranks} that {@code stored} holds with the placeholder, in {@code ranks}' order; a rank not
     * catalogued, or no longer the placeholder, is counted at INFO.
     */
    private static Map<ArachnidRankName, Stored> placeholders(Set<ArachnidRankName> ranks, Map<ArachnidRankName, Stored> stored,
                                                              MethodObserver methodObserver) {
        Map<ArachnidRankName, Stored> placeholders = new LinkedHashMap<ArachnidRankName, Stored>();
        for (ArachnidRankName rank : ranks) {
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
     * {@link #stored}, read again after the model call, so a rank edited or removed while the model wrote is seen.
     */
    @SuppressRepeatedSelect(reason = "The freshness re-read after the model call repeats the batch's first read by design"
            + " (one batched read per kind, never per rank): a hand edit made during the call must never be overwritten,"
            + " and no single read can see both before and after the call.")
    private Map<ArachnidRankName, Stored> storedAgain(Set<ArachnidRankName> ranks, MethodObserver methodObserver) {
        return stored(ranks, methodObserver);
    }

    /**
     * The catalogued ranks among {@code ranks}: one read per kind present. A stored rank that breaks its own rules is
     * counted at WARN and left out, so it is never sent to the model.
     */
    private Map<ArachnidRankName, Stored> stored(Set<ArachnidRankName> ranks, MethodObserver methodObserver) {
        Set<ArachnidOrderName> orders = new LinkedHashSet<ArachnidOrderName>();
        Set<ArachnidFamilyName> families = new LinkedHashSet<ArachnidFamilyName>();
        Set<ArachnidGenusName> genera = new LinkedHashSet<ArachnidGenusName>();
        for (ArachnidRankName rank : ranks) {
            switch (rank) {
                case ArachnidOrderName order -> orders.add(order);
                case ArachnidFamilyName family -> families.add(family);
                case ArachnidGenusName genus -> genera.add(genus);
                default -> {
                }
            }
        }
        Map<ArachnidRankName, Stored> stored = new LinkedHashMap<ArachnidRankName, Stored>();
        if (!orders.isEmpty()) {
            arachnidQuery.orders().findByNameSet(orders).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedOrder")))
                    .forEach(order -> stored.put(order.name(),
                            new Stored(NamedValues.value(order.order()), order.description(), NamedValues.value(order.order()),
                                    null, null, (description, saving) -> {
                                        // The record the save builds is observed before it is stored.
                                        ArachnidOrder updated = order.withDescription(description);
                                        saving.state(s -> s.namedEntity(updated, "order")).throwWhenInvalid();
                                        commands.orders().update(updated);
                                    })));
        }
        if (!families.isEmpty()) {
            arachnidQuery.families().findByNameSet(families).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedFamily")))
                    .forEach(family -> stored.put(family.name(),
                            new Stored(NamedValues.value(family.family()), family.description(),
                                    StringUtils.capitalize(NamedValues.value(family.orderName())),
                                    NamedValues.value(family.family()), null, (description, saving) -> {
                                        // The record the save builds is observed before it is stored.
                                        ArachnidFamily updated = family.withDescription(description);
                                        saving.state(s -> s.namedEntity(updated, "family")).throwWhenInvalid();
                                        commands.families().update(updated);
                                    })));
        }
        if (!genera.isEmpty()) {
            arachnidQuery.genera().findByNameSet(genera).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedGenus")))
                    .forEach(genus -> stored.put(genus.name(),
                            new Stored(NamedValues.value(genus.genus()), genus.description(), null,
                                    NamedValues.value(genus.family()), NamedValues.value(genus.genus()),
                                    (description, saving) -> {
                                        // The record the save builds is observed before it is stored.
                                        ArachnidGenus updated = genus.withDescription(description);
                                        saving.state(s -> s.namedEntity(updated, "genus")).throwWhenInvalid();
                                        commands.genera().update(updated);
                                    })));
        }
        return stored;
    }

    /**
     * The one lineage the ranks hold between them: Arachnida, and the first order, family and genus any of them
     * names. A family or genus contributes its family's name, and a genus its own, so a genus's family anchors it.
     */
    private static EolProposedLineage lineageOf(Map<ArachnidRankName, Stored> ranks) {
        @Nullable String order = null;
        @Nullable String family = null;
        @Nullable String genus = null;
        for (Stored stored : ranks.values()) {
            order = order != null ? order : stored.order();
            family = family != null ? family : stored.family();
            genus = genus != null ? genus : stored.genus();
        }
        return new EolProposedLineage(KINGDOM, ANCHOR, order, family, genus, null);
    }

    /** The counted name of a fallback, by the kind of rank: a few fixed names, never the rank's own. */
    private static String descriptionWritten(ArachnidRankName rank) {
        return switch (rank) {
            case ArachnidOrderName order -> "orderDescriptionWritten";
            case ArachnidFamilyName family -> "familyDescriptionWritten";
            default -> "genusDescriptionWritten";
        };
    }
}
