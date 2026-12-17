package com.naturalist.arachnids;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class ArachnidGenusTestEntitySource extends TestEntitySource<ArachnidGenusName, ArachnidGenus> {

    public ArachnidGenusTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-genera.json");
    }

    @Override
    protected List<ForeignKeyConstraint<ArachnidGenus, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "familyName",
                ArachnidGenus::familyName,
                ArachnidFamilyTestEntitySource.class));
    }

    /** A page names one genus, as the rdbms unique index on arachnid_genus.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<ArachnidGenus>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<ArachnidGenus, ?> valueFunction() {
                return ArachnidGenus::eolPage;
            }
        });
    }
}
