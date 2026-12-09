package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;
import java.util.function.Function;

public class EolTaxonTestEntitySource extends TestEntitySource<EolTaxonName, EolTaxon> {

    public EolTaxonTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-taxa.json");
    }

    @Override
    protected List<UniqueConstraint<EolTaxon>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "pageId";
            }

            @Override
            public Function<EolTaxon, ?> valueFunction() {
                return EolTaxon::pageId;
            }
        });
    }

    /** A taxon's parent is a taxon of this same source; the framework checks a loaded file once all of it is in. */
    @Override
    protected List<ForeignKeyConstraint<EolTaxon, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "parent",
                EolTaxon::parent,
                EolTaxonTestEntitySource.class));
    }
}
