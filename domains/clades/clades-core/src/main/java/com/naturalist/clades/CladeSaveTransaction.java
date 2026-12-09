package com.naturalist.clades;

import com.naturalist.clades.CladeEntityCollections.InfoCollection;
import com.naturalist.clades.CladeEntityCollections.ReferenceCollection;
import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.data.Transaction;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.CitationQuery;
import com.naturalist.observability.Level;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Writes a whole {@link Clade} in one transaction, after checking the rules that span clades and domains (see
 * {@link CladeCommand}): its info is saved, then its references brought in line with the stored ones (those it no
 * longer has deleted, new ones inserted, the rest left with their ids).
 * <p>
 * Each write reads three times, whatever the clade: the clades touching its EOL nodes, the library citations it
 * names, and its stored references. A broken rule is a refusal, not a fault: it is counted at {@link Level#WARN} under
 * the rule's name and thrown as an {@link InvariantViolationException} naming it. A stored neighbour or reference that
 * fails its own invariants is counted at WARN and left out, since a bad row elsewhere is not this write's to refuse.
 */
@DomainService
class CladeSaveTransaction extends Transaction<Clade> {

    private final CladeRepository.InfoRepository infoRepository;
    private final CladeRepository.ReferenceRepository referenceRepository;
    private final CitationQuery citationQuery;

    CladeSaveTransaction(CladeRepository.InfoRepository infoRepository,
                         CladeRepository.ReferenceRepository referenceRepository,
                         CitationQuery citationQuery) {
        this.infoRepository = Objects.requireNonNull(infoRepository, "infoRepository");
        this.referenceRepository = Objects.requireNonNull(referenceRepository, "referenceRepository");
        this.citationQuery = Objects.requireNonNull(citationQuery, "citationQuery");
    }

    /**
     * Refuses {@code clade} when it would share its EOL node with another bookmark, overlap without nesting (or
     * duplicate) another between-rungs clade under the same upper node, or name a citation the library does not hold;
     * otherwise saves its info and brings its references in line. The clade's own stored version is not "another": a
     * save never collides with itself.
     */
    @Override
    protected void doExecute(Clade clade) {
        CladeInfo info = clade.info();
        InfoCollection neighbours = InfoCollection.of(infoRepository.getByEolNodes(info.placement().nodes()));
        Set<CitationName> citations = clade.citations();
        Set<CitationName> known = citations.isEmpty()
                ? Set.of()
                : citationQuery.findByNameSet(citations).stream()
                .map(Citation::name)
                .collect(Collectors.toSet());
        // every rule is evaluated before the throw, so the exception names each one the clade breaks
        observer().state("doExecute", s -> s
                .isFalse(neighbours.sharesBookmarkWith(info), "uniqueBookmark")
                .isTrue(neighbours.nestsOrStaysApartFrom(info), "nestedOrDisjoint")
                .isFalse(neighbours.duplicatesPlacementOf(info), "distinctPlacement")
                .isTrue(known.containsAll(citations), "referencesKnown"))
                .throwWhenInvalid();
        infoRepository.save(info);
        replaceReferences(clade);
    }

    /** Deletes the stored references whose citation {@code clade} no longer names, and inserts the new ones. */
    private void replaceReferences(Clade clade) {
        ReferenceCollection stored = ReferenceCollection.of(referenceRepository.getByCladeNames(Set.of(clade.name())));
        Set<CladeReferenceId> dropped = stored.droppedFor(clade.citations());
        if (!dropped.isEmpty()) {
            referenceRepository.delete(dropped);
        }
        stored.addedFor(clade.references()).forEach(referenceRepository::insert);
    }
}
