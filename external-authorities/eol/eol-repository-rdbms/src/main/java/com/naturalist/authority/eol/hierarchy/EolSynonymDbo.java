package com.naturalist.authority.eol.hierarchy;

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
 * Row of {@code eol_hierarchy.synonym}. The accepted taxon is stored as {@code accepted_id} (FK-enforced); the
 * DBO carries its {@code taxon_id} in {@link #acceptedTaxonId} for the mapper's JOIN projection (read) and
 * lookup (write).
 */
@DboSchema(table = "synonym", primaryKey = "id", unique = {"synonym_id"},
        foreignKeys = @Fk(columns = "accepted_id", references = "taxon(id)"),
        entity = EolSynonym.class)
final class EolSynonymDbo implements Dbo {
    Long id;                   // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String synonymId;          // the slug, e.g. syn-000000000001
    String acceptedTaxonId;    // JOIN projection (read) / lookup key (write); stored as accepted_id
    String scientificName;
    String canonicalName;
    String authorship;
    String rank;
    String datasetId;
    String source;
    String furtherInformation;
    String matchKey;

    private static final Observer observer = Observer.forClass(EolSynonymDbo.class);

    static EolSynonymDbo from(EolSynonym s) {
        observer.arguments("from", i -> i
                .namedEntity(s, "s"))
                .throwWhenInvalid();
        EolSynonymDbo d = new EolSynonymDbo();
        d.synonymId = NamedValues.value(s.name());
        d.acceptedTaxonId = NamedValues.value(s.acceptedTaxon());
        d.scientificName = s.scientificName();
        d.canonicalName = s.canonicalName();
        d.authorship = s.authorship();
        d.rank = s.rank() == null ? null : NamedValues.value(s.rank());
        d.datasetId = s.provenance().datasetId();
        d.source = s.provenance().source();
        d.furtherInformation = s.provenance().furtherInformation() == null
                ? null : NamedValues.value(s.provenance().furtherInformation());
        d.matchKey = EolSearchName.of(s.canonicalName()).matchKey();
        return d;
    }

    EolSynonym toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EolSynonym(
                EolSynonymName.of(synonymId),
                EolTaxonName.of(acceptedTaxonId),
                scientificName,
                canonicalName,
                authorship,
                rank == null ? null : EolRank.of(rank),
                new EolProvenance(datasetId, source, furtherInformation == null ? null : WebAddress.of(furtherInformation)));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(synonymId, "synonymId")
                .maxLength(synonymId, 16, "synonymId")
                .kebabFormat(acceptedTaxonId, "acceptedTaxonId")
                .notBlank(scientificName, "scientificName")
                .notBlank(canonicalName, "canonicalName")
                .maxLength(rank, EolRank.MAX_LENGTH, "rank")
                .notBlank(datasetId, "datasetId")
                .notBlank(source, "source")
                .notNull(matchKey, "matchKey");
    }
}
