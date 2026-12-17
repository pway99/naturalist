package com.naturalist.arachnids;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class ArachnidFamilyTestEntitySource extends TestEntitySource<ArachnidFamilyName, ArachnidFamily> {

    public ArachnidFamilyTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-families.json");
    }

    @Override
    protected List<ForeignKeyConstraint<ArachnidFamily, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "orderName",
                ArachnidFamily::orderName,
                ArachnidOrderTestEntitySource.class));
    }

    /** A page names one family, as the rdbms unique index on arachnid_family.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<ArachnidFamily>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<ArachnidFamily, ?> valueFunction() {
                return ArachnidFamily::eolPage;
            }
        });
    }
}
