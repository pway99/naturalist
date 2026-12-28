package com.naturalist.arachnids;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.SuppressRepeatedSelect;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescription;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.identification.ReceiverExtrasSchema;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.except;

/**
 * Describes arachnid orders, families, genera and species from what EOL knows of their pages, and cites the facts each
 * description uses. The ranks' pages come from one placement of the lineage they sit on (EOL's
 * {@link EolHierarchyQuery.TaxonQuery#place}, which tells homonyms apart by their lineage), and the facts of every page
 * from one {@link EolRankSource} call, however many ranks. The description command describes the ranks
 * identification saved as placeholders through here (and the one the admin's Redescribe button asks for), and the
 * receiver describes inline the rank an EOL page a naturalist named creates, a species included.
 */
@DomainService
class ArachnidRankDescriber {

    /** The note on a citation attributed for a fact a rank's description uses. */
    static final String FACT_NOTE = "A TraitBank fact its description uses";

    private static final String EXPERT_WORD = "arachnologist";

    private static final ArachnidsDomain ARACHNIDS_DOMAIN = new ArachnidsDomain();

    private static final Observer observer = Observer.forClass(ArachnidRankDescriber.class);

    /**
     * A rank's written description, with the citations of the facts it states, and the EOL page its lineage step
     * placed it on: null when EOL did not place it, or placed it on a step with no page.
     */
    record CitedDescription(RankDescription written, List<OnlineSource> citations, @Nullable EolPageId page)
            implements ReadModel {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(written, "written")
                    .observableCollection(citations, "citations")
                    .namedValueOrNull(page, "page");
        }
    }

    private final EolHierarchyQuery hierarchy;
    private final EolRankSource rankSource;
    private final RankDescriptionWriter rankDescriptionWriter;
    private final LibraryCommand libraryCommand;

    ArachnidRankDescriber(EolHierarchyQuery hierarchy,
                          EolRankSource rankSource,
                          LibraryCommand libraryCommand,
                          RankDescriptionWriter rankDescriptionWriter) {
        this.hierarchy = hierarchy;
        this.rankSource = rankSource;
        this.rankDescriptionWriter = rankDescriptionWriter;
        this.libraryCommand = libraryCommand;
    }

    /**
     * Writes each rank's description, under the name {@code ranks} gives it, from EOL's facts for its page on
     * {@code lineage}, placed here, or on {@code placed} when the caller already has the lineage's placement. A rank
     * whose page has no facts is written from its EOL lineage and cites nothing. A rank EOL does not place on the
     * lineage, or any failure on the way, answers the placeholder and no citations: identification never waits on this.
     */
    Map<ArachnidRankName, CitedDescription> describe(Map<ArachnidRankName, String> ranks, EolProposedLineage lineage,
                                                     @Nullable EolPlacement placed) {
        return describe(ranks, lineage, placed, null);
    }

    /**
     * As {@link #describe(Map, EolProposedLineage, EolPlacement)}, asking each family's call also for
     * {@code familyExtras} (a new family's required hunting strategy), answered in its description's extras; the other
     * ranks' calls ask for none.
     */
    Map<ArachnidRankName, CitedDescription> describe(Map<ArachnidRankName, String> ranks, EolProposedLineage lineage,
                                                     @Nullable EolPlacement placed,
                                                     @Nullable ReceiverExtrasSchema familyExtras) {
        MethodObserver methodObserver = observer.forMethod("describe");
        methodObserver.arguments(i -> i
                .notNull(ranks, "ranks")
                .valueObject(lineage, "lineage")
                .readModelOrNull(placed, "placed")
                .valueObjectOrNull(familyExtras, "familyExtras"))
                .throwWhenInvalid();
        for (Map.Entry<ArachnidRankName, String> rank : ranks.entrySet()) {
            methodObserver.arguments(i -> i
                    .observable(rank.getKey(), "ranks")
                    .isTrue(rankWord(rank.getKey()) != null, "rankDescribable")
                    .notBlank(rank.getValue(), "ranks"))
                    .throwWhenInvalid();
        }
        Map<ArachnidRankName, CitedDescription> described = new LinkedHashMap<ArachnidRankName, CitedDescription>();
        if (ranks.isEmpty()) {
            return described;
        }

        // one placement of the lineage gives every rank's page
        @Nullable EolLineage placedLineage = placed != null ? placedLineage(placed) : placedLineage(methodObserver, lineage);
        List<EolLineage.Step> steps = placedLineage == null ? List.of() : placedLineage.steps();
        Map<ArachnidRankName, Integer> stepOf = new LinkedHashMap<ArachnidRankName, Integer>();
        Set<EolPageId> pages = new LinkedHashSet<EolPageId>();
        for (ArachnidRankName rank : ranks.keySet()) {
            int index = stepIndex(steps, rank);
            if (index >= 0) {
                stepOf.put(rank, index);
                if (steps.get(index).pageId() != null) {
                    pages.add(steps.get(index).pageId());
                }
            }
        }
        // and one read the facts of every page, from the lineage the placement read
        RankFactsCollection facts = placedLineage == null ? RankFactsCollection.empty()
                : factsOf(methodObserver, placedLineage, pages);

        for (Map.Entry<ArachnidRankName, String> rank : ranks.entrySet()) {
            Integer index = stepOf.get(rank.getKey());
            // a rank EOL does not place on the lineage has nothing to be described from: it keeps the placeholder
            if (methodObserver.state(s -> s
                    .notNull(index, "rankPlaced"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                described.put(rank.getKey(), placeholder());
                continue;
            }
            described.put(rank.getKey(), describe(methodObserver, rank.getValue(), steps, index, facts,
                    rank.getKey() instanceof ArachnidFamilyName ? familyExtras : null));
        }
        return described;
    }

    /** Attributes each citation to {@code rank}; one that is invalid or fails is counted and the others still go on. */
    @SuppressRepeatedSelect(reason = "Each citation attributes in its own library transaction, so one failure leaves "
            + "the others standing.")
    void cite(ArachnidRankName rank, List<OnlineSource> citations) {
        MethodObserver methodObserver = observer.forMethod("cite");
        methodObserver.arguments(i -> i
                .observable(rank, "rank")
                .notNull(citations, "citations"))
                .throwWhenInvalid();
        List<OnlineSource> valid = citations.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, citation) -> i.namedEntity(citation, "citation")))
                .toList();
        for (OnlineSource citation : valid) {
            try {
                CitationAttribution attribution =
                        new CitationAttribution(citation, new EntityRef(ARACHNIDS_DOMAIN, (EntityName) rank), FACT_NOTE);
                if (methodObserver.state(s -> s
                        .aggregate(attribution, "attribution"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    continue;
                }
                libraryCommand.attributeCitation(attribution);
            } catch (Exception e) {
                // Degraded -- deliberately swallowed: attributeCitation is its own library transaction, so a
                // failure leaves the other citations, and the description, standing.
                methodObserver.noticeError("citationAttribute", e, Handling.SWALLOWED);
            }
        }
    }

    /**
     * Writes one placed rank from its page's facts when EOL has them, else from its lineage. A description that fell
     * back to the placeholder states none of the facts, so it cites none.
     */
    private CitedDescription describe(MethodObserver methodObserver, String displayName, List<EolLineage.Step> steps,
                                      int index, RankFactsCollection facts, @Nullable ReceiverExtrasSchema extras) {
        @Nullable EolPageId page = steps.get(index).pageId();
        // facts that fail their own rules are not stated; each citation is checked by whoever cites it
        Optional<EolRankFacts> valid = Optional.ofNullable(page)
                .flatMap(facts::forPage)
                .filter(methodObserver.validState(Level.WARN, (s, read) -> s
                        .valueObject(read, "facts", except(EolRankFacts::citations))));
        String source = valid.map(EolRankFacts::text).orElseGet(() -> lineageSummary(steps, index));
        RankDescription written = rankDescriptionWriter.describe(displayName, EXPERT_WORD, source, extras);
        List<OnlineSource> cited = Boolean.TRUE.equals(written.fallback())
                ? List.of() : valid.map(EolRankFacts::citations).orElse(List.of());
        return new CitedDescription(written, cited, page);
    }

    /**
     * EOL's lineage for where {@code lineage} lands; null when it lands nowhere. A failing placement is noticed and
     * answers none: every rank keeps the placeholder and identification goes on.
     */
    private @Nullable EolLineage placedLineage(MethodObserver methodObserver, EolProposedLineage lineage) {
        EolPlacement placement;
        try {
            placement = hierarchy.taxa().place(lineage);
        } catch (Exception e) {
            // degraded: the ranks keep the placeholder
            methodObserver.noticeError("hierarchyPlace", e, Handling.SWALLOWED);
            return null;
        }
        // a placement that fails its own rules is treated as none
        if (methodObserver.state(s -> s
                .readModel(placement, "placement"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return placedLineage(placement);
    }

    private static @Nullable EolLineage placedLineage(EolPlacement placement) {
        return placement.isPlaced() ? placement.lineage() : null;
    }

    /**
     * What EOL says of each page on the lineage, read together: one call, however many pages, and the lineage is not
     * read again. A failing source is noticed and answers none: the ranks are described from their lineage and
     * identification goes on.
     */
    private RankFactsCollection factsOf(MethodObserver methodObserver, EolLineage lineage, Set<EolPageId> pages) {
        if (pages.isEmpty()) {
            return RankFactsCollection.empty();
        }
        try {
            return rankSource.factsFor(lineage, pages);
        } catch (Exception e) {
            // degraded: the ranks are described from their lineage instead
            methodObserver.noticeError("factsLookup", e, Handling.SWALLOWED);
            return RankFactsCollection.empty();
        }
    }

    /**
     * The index of the lineage step that is {@code rank}: its rank, and its name as the rank's slug (a species'
     * binomial with its words joined by hyphens, as the catalogue names it); -1 when none.
     */
    private static int stepIndex(List<EolLineage.Step> steps, ArachnidRankName rank) {
        String word = rankWord(rank);
        String slug = NamedValues.value((EntityName) rank);
        for (int i = 0; i < steps.size(); i++) {
            EolLineage.Step step = steps.get(i);
            if (step.rank() != null && word != null && word.equals(NamedValues.value(step.rank()))
                    && slugOf(step.canonicalName()).equals(slug)) {
                return i;
            }
        }
        return -1;
    }

    /** A canonical name as a catalogue slug: lower-cased, its whitespace runs joined by single hyphens. */
    private static String slugOf(String canonicalName) {
        return canonicalName.strip().toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "-");
    }

    /** EOL's word for the rank; null for a rank this describer does not describe. */
    private static @Nullable String rankWord(ArachnidRankName rank) {
        return switch (rank) {
            case ArachnidOrderName order -> "order";
            case ArachnidFamilyName family -> "family";
            case ArachnidGenusName genus -> "genus";
            case ArachnidSpeciesName species -> "species";
            case null, default -> null;
        };
    }

    /** The rank's EOL lineage as the description's source text, root first, each step with its rank where EOL gives one. */
    private static String lineageSummary(List<EolLineage.Step> steps, int index) {
        return "Lineage in the Encyclopedia of Life, root first: " + steps.subList(0, index + 1).stream()
                .map(step -> step.rank() == null
                        ? step.canonicalName() : step.canonicalName() + " (" + NamedValues.value(step.rank()) + ")")
                .collect(Collectors.joining(" > "));
    }

    private static CitedDescription placeholder() {
        return new CitedDescription(
                new RankDescription(Description.PLACEHOLDER, List.of(), null, Boolean.TRUE),
                List.of(), null);
    }
}
