package com.naturalist.insects;

import com.naturalist.data.NaturalistDatabase;
import java.util.function.Function;
import java.util.List;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.TestEntitySource;

public class InsectOrderTestEntitySource extends TestEntitySource<InsectOrderName, InsectOrderInfo> {

    public InsectOrderTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("insects/insect-orders.json");
    }

    /** A page names one order, as the rdbms unique index on insect_order.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<InsectOrderInfo>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<InsectOrderInfo, ?> valueFunction() {
                return InsectOrderInfo::eolPage;
            }
        });
    }
}
