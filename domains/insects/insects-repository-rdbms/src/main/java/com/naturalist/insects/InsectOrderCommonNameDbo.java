package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of an {@link InsectOrderInfo}'s {@code Set<CommonName>}. The stored reference
 * is the numeric {@code order_id} (FK-enforced); the DBO carries the order's {@code name} — the
 * mapper JOINs {@code insect_order} to project it on read and nested-selects {@code insect_order.id}
 * from it on write, so no name is persisted here and nothing can drift.
 */
@DboSchema(table = "insect_order_common_name", primaryKey = "order_id,label",
        foreignKeys = @Fk(columns = "order_id", references = "insect_order(id)"),
        entity = InsectOrderInfo.class)
final class InsectOrderCommonNameDbo implements Dbo {
    String orderName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;

    private static final Observer observer = Observer.forClass(InsectOrderCommonNameDbo.class);

    static InsectOrderCommonNameDbo from(InsectOrderName orderName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(orderName, "orderName")
                .namedValue(commonName, "commonName"))
                .throwWhenInvalid();
        InsectOrderCommonNameDbo d = new InsectOrderCommonNameDbo();
        d.orderName = NamedValues.value(orderName);
        d.label = NamedValues.value(commonName);
        return d;
    }

    CommonName toCommonName() {
        observer.state("toCommonName", s -> s.observable(this, "row")).observe(Level.WARN);
        return CommonName.of(label);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(orderName, "orderName")
                .notBlank(label, "label")
                .maxLength(label, CommonName.MAX_LENGTH, "label");
    }
}
