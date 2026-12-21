package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Named;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * One kind of rank a domain catalogues (its orders, say), as the backfill reads and writes it: a page of the
 * catalogue, the page a rank already holds, the lineage that places it on EOL, and the write that gives it a page.
 */
final class RankKind<R extends Named<? extends EntityName>> {

    private static final Observer observer = Observer.forClass(RankKind.class);

    private final String kind;
    private final Function<PageRequest, Page<R>> page;
    private final Function<R, @Nullable EolPageId> eolPage;
    private final Function<R, EolProposedLineage> lineage;
    private final BiConsumer<R, EolPageId> write;

    /**
     * @param kind    the counted name of a stored rank that fails its invariants ({@code insectOrder}): a fixed word
     * @param page    one page of this kind's catalogue
     * @param eolPage the EOL page a rank holds, or null
     * @param lineage the names EOL places the rank by
     * @param write   stores the rank with that page
     */
    RankKind(String kind, Function<PageRequest, Page<R>> page, Function<R, @Nullable EolPageId> eolPage,
             Function<R, EolProposedLineage> lineage, BiConsumer<R, EolPageId> write) {
        this.kind = kind;
        this.page = page;
        this.eolPage = eolPage;
        this.lineage = lineage;
        this.write = write;
    }

    /** One page of this kind's catalogue. */
    Page<R> read(PageRequest request) {
        return page.apply(request);
    }

    /**
     * The ranks on a page that hold no EOL page yet, each with its lineage and its write. A stored rank that fails
     * its invariants is counted at WARN under its kind and left out.
     */
    List<EolPageBackfill.Candidate> candidates(Page<R> read) {
        MethodObserver methodObserver = observer.forMethod("candidates");
        methodObserver.arguments(i -> i.valueObject(read, "read")).throwWhenInvalid();
        return read.content().stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, rank) -> i.namedEntity(rank, kind)))
                .filter(rank -> eolPage.apply(rank) == null)
                .map(rank -> new EolPageBackfill.Candidate(rank.key(), lineage.apply(rank),
                        found -> write.accept(rank, found)))
                .toList();
    }
}
