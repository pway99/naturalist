package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Row of {@code eol_hierarchy.taxon}. The parent is stored as {@code parent_id} (FK-enforced, self-referencing);
 * the DBO carries the parent's {@code taxon_id} in {@link #parentTaxonId} for the mapper's JOIN projection
 * (read) and its lookup (write). {@link #matchKey} is computed on {@link #from} and stored for name matching.
 */
@DboSchema(table = "taxon", primaryKey = "id", unique = {"taxon_id"},
        foreignKeys = @Fk(columns = "parent_id", references = "taxon(id)"),
        entity = EolTaxon.class)
final class EolTaxonDbo implements Dbo {
    Long id;                   // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String taxonId;            // the slug, e.g. eol-000001071526
    String parentTaxonId;      // JOIN projection (read) / lookup key (write); stored as parent_id. Null for the root.
    String scientificName;
    String canonicalName;
    String authorship;
    String rank;
    Long pageId;
    Integer landmark;
    String datasetId;
    String source;
    String furtherInformation;
    String matchKey;
    Long startPageId;          // batched lineage select only: the page id whose lineage the row belongs to; not a column.
    String startTaxonId;       // batched lineage select by name only: the taxon whose lineage the row belongs to; not a column.

    private static final Observer observer = Observer.forClass(EolTaxonDbo.class);

    static EolTaxonDbo from(EolTaxon t) {
        observer.arguments("from", i -> i
                .namedEntity(t, "t"))
                .throwWhenInvalid();
        EolTaxonDbo d = new EolTaxonDbo();
        d.taxonId = NamedValues.value(t.name());
        d.parentTaxonId = t.parent() == null ? null : NamedValues.value(t.parent());
        d.scientificName = t.scientificName();
        d.canonicalName = t.canonicalName();
        d.authorship = t.authorship();
        d.rank = t.rank() == null ? null : NamedValues.value(t.rank());
        d.pageId = t.pageId() == null ? null : Long.valueOf(NamedValues.value(t.pageId()));
        d.landmark = t.landmark() == null ? null : NamedValues.value(t.landmark());
        d.datasetId = t.provenance().datasetId();
        d.source = t.provenance().source();
        d.furtherInformation = t.provenance().furtherInformation() == null
                ? null : NamedValues.value(t.provenance().furtherInformation());
        d.matchKey = EolSearchName.of(t.canonicalName()).matchKey();
        return d;
    }

    EolTaxon toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EolTaxon(
                EolTaxonName.of(taxonId),
                parentTaxonId == null ? null : EolTaxonName.of(parentTaxonId),
                scientificName,
                canonicalName,
                authorship,
                rank == null ? null : EolRank.of(rank),
                pageId == null ? null : EolPageId.of(String.valueOf(pageId)),
                landmark == null ? null : EolLandmark.of(landmark),
                new EolProvenance(datasetId, source, furtherInformation == null ? null : WebAddress.of(furtherInformation)));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(taxonId, "taxonId")
                .maxLength(taxonId, 16, "taxonId")
                .notBlank(scientificName, "scientificName")
                .notBlank(canonicalName, "canonicalName")
                .maxLength(rank, EolRank.MAX_LENGTH, "rank")
                .atLeastOrNull(pageId, 1L, "pageId")
                .inRangeOrNull(landmark, 1, 3, "landmark")
                .notBlank(datasetId, "datasetId")
                .notBlank(source, "source")
                .notNull(matchKey, "matchKey");
    }
}
