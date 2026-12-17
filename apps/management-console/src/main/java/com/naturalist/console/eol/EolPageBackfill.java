package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Named;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Gives every catalogued insect, plant and arachnid rank that holds no EOL page yet the page EOL places it on. It reads
 * the catalogues a page of each rank kind at a time, all kinds of all domains in one round, places the round's ranks
 * with one batched {@link EolHierarchyQuery.TaxonQuery#placeAll}, and writes each page through the domain's own command.
 * A rank is given a page only when EOL places its own name: one EOL does not place stays without a page, counted at
 * INFO ({@code rankPlaced}). A page another rank of the same domain already holds, or that two ranks of a round land
 * on, is our own broken data: counted at WARN ({@code pageHeldByAnotherRank}) and left off. A write that fails is
 * noticed and skipped. Nothing here throws out of the backfill for one rank.
 */
@Component
class EolPageBackfill {

    /** Ranks of each kind read per round; a round places up to this many per kind in one read. */
    static final int ROUND_SIZE = 100;

    private static final Observer observer = Observer.forClass(EolPageBackfill.class);

    private final EolHierarchyQuery hierarchy;
    private final List<RankPages> domains;

    EolPageBackfill(EolHierarchyQuery hierarchy, List<RankPages> domains) {
        this.hierarchy = Objects.requireNonNull(hierarchy, "hierarchy");
        this.domains = List.copyOf(Objects.requireNonNull(domains, "domains"));
    }

    /** A rank without a page: its key, the lineage EOL places it by, and the write that gives it a page. */
    record Candidate(Object rank, EolProposedLineage lineage, Consumer<EolPageId> write) {
    }

    /** What a backfill did: pages written, ranks EOL did not place, pages held elsewhere, writes that failed. */
    record Report(int written, int unplaced, int held, int failed) {

        Report plus(Report other) {
            return new Report(written + other.written, unplaced + other.unplaced, held + other.held,
                    failed + other.failed);
        }
    }

    /** Backfills every round, until no kind of any domain has a page left to read. */
    Report backfill() {
        Report report = new Report(0, 0, 0, 0);
        int round = 0;
        boolean more = true;
        while (more) {
            Round read = read(PageRequest.of(round, ROUND_SIZE));
            report = report.plus(backfillRound(read.candidates()));
            more = read.more();
            round++;
        }
        return report;
    }

    private record Round(Map<RankPages, List<Candidate>> candidates, boolean more) {
    }

    /** One page of each kind of each domain: the ranks on them that hold no page, and whether any kind has more. */
    private Round read(PageRequest request) {
        MethodObserver methodObserver = observer.forMethod("read");
        Map<RankPages, List<Candidate>> candidates = new LinkedHashMap<>();
        boolean more = false;
        for (RankPages domain : domains) {
            List<Candidate> domainCandidates = new ArrayList<>();
            for (RankKind<?> kind : domain.kinds()) {
                more |= readKind(methodObserver, kind, request, domainCandidates);
            }
            candidates.put(domain, domainCandidates);
        }
        return new Round(candidates, more);
    }

    private static <R extends Named<? extends EntityName>> boolean readKind(
            MethodObserver methodObserver, RankKind<R> kind, PageRequest request, List<Candidate> into) {
        Page<R> page = kind.read(request);
        into.addAll(kind.candidates(methodObserver, page));
        return page.hasNext();
    }

    /** Places one round's ranks in one read and writes each page EOL places a rank on. */
    private Report backfillRound(Map<RankPages, List<Candidate>> round) {
        MethodObserver methodObserver = observer.forMethod("backfillRound");
        Set<EolProposedLineage> lineages = new LinkedHashSet<>();
        round.values().forEach(candidates -> candidates.forEach(candidate -> lineages.add(candidate.lineage())));
        if (lineages.isEmpty()) {
            return new Report(0, 0, 0, 0);
        }
        Map<EolProposedLineage, EolPlacement> placements = hierarchy.taxa().placeAll(lineages);

        int written = 0;
        int unplaced = 0;
        int held = 0;
        int failed = 0;
        for (Map.Entry<RankPages, List<Candidate>> domain : round.entrySet()) {
            List<Map.Entry<Candidate, EolPageId>> found = new ArrayList<>();
            for (Candidate candidate : domain.getValue()) {
                EolPageId page = pageOf(candidate.lineage(), placements.get(candidate.lineage()));
                if (methodObserver.state(s -> s.isTrue(page != null, "rankPlaced")).observe(Level.INFO).isNotValid()) {
                    unplaced++;
                } else {
                    found.add(Map.entry(candidate, page));
                }
            }
            if (found.isEmpty()) {
                continue;
            }
            Map<EolPageId, ?> holders =
                    domain.getKey().ranksOnPages(pagesOf(found));
            Map<EolPageId, Object> taken = new HashMap<>(holders);
            for (Map.Entry<Candidate, EolPageId> rank : found) {
                Object holder = taken.putIfAbsent(rank.getValue(), rank.getKey().rank());
                if (methodObserver.state(s -> s
                        .isTrue(holder == null || holder.equals(rank.getKey().rank()), "pageHeldByAnotherRank"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    held++;
                    continue;
                }
                try {
                    rank.getKey().write().accept(rank.getValue());
                    written++;
                } catch (RuntimeException e) {
                    methodObserver.noticeError("rankUpdate", e, Handling.SWALLOWED);
                    failed++;
                }
            }
        }
        return new Report(written, unplaced, held, failed);
    }

    private static Set<EolPageId> pagesOf(List<Map.Entry<Candidate, EolPageId>> found) {
        Set<EolPageId> pages = new LinkedHashSet<>();
        found.forEach(rank -> pages.add(rank.getValue()));
        return pages;
    }

    /**
     * The page EOL places a lineage's deepest name on, or null when it places another taxon (a higher rank of the
     * lineage, say) or one without a page.
     */
    private static @Nullable EolPageId pageOf(EolProposedLineage lineage, @Nullable EolPlacement placement) {
        if (placement == null || !placement.isPlaced()) {
            return null;
        }
        EolTaxon placed = placement.placed();
        String deepest = lineage.deepestFirst().getFirst().getValue();
        return placed != null && placed.canonicalName().equalsIgnoreCase(deepest) ? placed.pageId() : null;
    }
}
