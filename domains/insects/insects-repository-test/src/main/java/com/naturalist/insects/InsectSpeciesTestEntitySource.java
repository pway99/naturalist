package com.naturalist.insects;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class InsectSpeciesTestEntitySource extends TestEntitySource<InsectSpeciesName, InsectSpeciesInfo> {

    public InsectSpeciesTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("insects/insect-species.json");
    }

    @Override
    protected List<ForeignKeyConstraint<InsectSpeciesInfo, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "genusName",
                InsectSpeciesInfo::genusName,
                InsectGenusTestEntitySource.class));
    }

    /** A page names one species, as the rdbms unique index on insect_species.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<InsectSpeciesInfo>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<InsectSpeciesInfo, ?> valueFunction() {
                return InsectSpeciesInfo::eolPage;
            }
        });
    }
}
