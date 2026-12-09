package com.naturalist.authority.eol.hierarchy;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class EolHierarchyQueryImpl implements EolHierarchyQuery {

    private final TaxonQuery taxonQuery;
    private final SynonymQuery synonymQuery;
    private final ReleaseQuery releaseQuery;

    EolHierarchyQueryImpl(TaxonQuery taxonQuery, SynonymQuery synonymQuery, ReleaseQuery releaseQuery) {
        Objects.requireNonNull(taxonQuery, "taxonQuery");
        Objects.requireNonNull(synonymQuery, "synonymQuery");
        Objects.requireNonNull(releaseQuery, "releaseQuery");
        this.taxonQuery = taxonQuery;
        this.synonymQuery = synonymQuery;
        this.releaseQuery = releaseQuery;
    }

    @Override
    public TaxonQuery taxa() {
        return taxonQuery;
    }

    @Override
    public SynonymQuery synonyms() {
        return synonymQuery;
    }

    @Override
    public ReleaseQuery releases() {
        return releaseQuery;
    }
}
