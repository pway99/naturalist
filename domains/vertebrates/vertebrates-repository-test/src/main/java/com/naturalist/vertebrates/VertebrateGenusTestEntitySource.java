package com.naturalist.vertebrates;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;
import java.util.function.Function;

public class VertebrateGenusTestEntitySource extends TestEntitySource<VertebrateGenusName, VertebrateGenus> {

    public VertebrateGenusTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/vertebrate-genera.json");
    }

    @Override
    protected List<ForeignKeyConstraint<VertebrateGenus, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "familyName",
                VertebrateGenus::familyName,
                VertebrateFamilyTestEntitySource.class));
    }

    /** An EOL page names one rank of a kind, as the table's unique index holds it; a rank may have none. */
    @Override
    protected List<UniqueConstraint<VertebrateGenus>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<VertebrateGenus, ?> valueFunction() {
                return VertebrateGenus::eolPage;
            }
        });
    }
}
