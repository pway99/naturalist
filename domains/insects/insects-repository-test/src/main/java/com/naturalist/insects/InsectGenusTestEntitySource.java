package com.naturalist.insects;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class InsectGenusTestEntitySource extends TestEntitySource<InsectGenusName, InsectGenusInfo> {

    public InsectGenusTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("insects/insect-genera.json");
    }

    @Override
    protected List<ForeignKeyConstraint<InsectGenusInfo, ?>> foreignKeyConstraints() {
        return List.of(
                ForeignKeyConstraint.of(
                        "familyName",
                        InsectGenusInfo::familyName,
                        InsectFamilyTestEntitySource.class));
    }

    /** A page names one genus, as the rdbms unique index on insect_genus.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<InsectGenusInfo>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<InsectGenusInfo, ?> valueFunction() {
                return InsectGenusInfo::eolPage;
            }
        });
    }
}
