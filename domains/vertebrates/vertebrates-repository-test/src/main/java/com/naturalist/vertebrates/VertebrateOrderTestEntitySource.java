package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;
import java.util.function.Function;

public class VertebrateOrderTestEntitySource extends TestEntitySource<VertebrateOrderName, VertebrateOrder> {

    public VertebrateOrderTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/vertebrate-orders.json");
    }

    /** An EOL page names one rank of a kind, as the table's unique index holds it; a rank may have none. */
    @Override
    protected List<UniqueConstraint<VertebrateOrder>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<VertebrateOrder, ?> valueFunction() {
                return VertebrateOrder::eolPage;
            }
        });
    }
}
