package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import java.util.function.Function;
import java.util.List;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.TestEntitySource;

/**
 * The arachnid orders represented in the garden — the top of the rank chain, so this source
 * declares no foreign key of its own. Every other rank source points, directly or
 * transitively, at one of these records.
 */
public class ArachnidOrderTestEntitySource extends TestEntitySource<ArachnidOrderName, ArachnidOrder> {

    public ArachnidOrderTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-orders.json");
    }

    /** A page names one order, as the rdbms unique index on arachnid_order.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<ArachnidOrder>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<ArachnidOrder, ?> valueFunction() {
                return ArachnidOrder::eolPage;
            }
        });
    }
}
