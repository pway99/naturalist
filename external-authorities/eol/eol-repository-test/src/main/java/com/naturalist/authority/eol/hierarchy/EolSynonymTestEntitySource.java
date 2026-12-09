package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class EolSynonymTestEntitySource extends TestEntitySource<EolSynonymName, EolSynonym> {

    public EolSynonymTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-synonyms.json");
    }

    @Override
    protected List<ForeignKeyConstraint<EolSynonym, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "acceptedTaxon",
                EolSynonym::acceptedTaxon,
                EolTaxonTestEntitySource.class));
    }
}
