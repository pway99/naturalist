package com.naturalist.vertebrates;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;
import java.util.function.Function;

public class VertebrateFamilyTestEntitySource extends TestEntitySource<VertebrateFamilyName, VertebrateFamily> {

    public VertebrateFamilyTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/vertebrate-families.json");
    }

    @Override
    protected List<ForeignKeyConstraint<VertebrateFamily, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "orderName",
                VertebrateFamily::orderName,
                VertebrateOrderTestEntitySource.class));
    }

    /** An EOL page names one rank of a kind, as the table's unique index holds it; a rank may have none. */
    @Override
    protected List<UniqueConstraint<VertebrateFamily>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<VertebrateFamily, ?> valueFunction() {
                return VertebrateFamily::eolPage;
            }
        });
    }
}
