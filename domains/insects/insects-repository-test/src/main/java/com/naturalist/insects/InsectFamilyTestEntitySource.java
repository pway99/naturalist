package com.naturalist.insects;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class InsectFamilyTestEntitySource extends TestEntitySource<InsectFamilyName, InsectFamilyInfo> {

    public InsectFamilyTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("insects/insect-families.json");
    }

    @Override
    protected List<ForeignKeyConstraint<InsectFamilyInfo, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "orderName",
                InsectFamilyInfo::orderName,
                InsectOrderTestEntitySource.class));
    }

    /** A page names one family, as the rdbms unique index on insect_family.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<InsectFamilyInfo>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<InsectFamilyInfo, ?> valueFunction() {
                return InsectFamilyInfo::eolPage;
            }
        });
    }
}
