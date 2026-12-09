package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one EOL node of a between-rungs {@link CladeInfo}'s lower set. The stored reference is the numeric
 * {@code clade_id} (FK-enforced); the DBO carries the clade's {@code name}, which the mapper JOINs on read and
 * nested-selects {@code clade.id} from on write.
 */
@DboSchema(table = "clade_lower_boundary", primaryKey = "clade_id,eol_node",
        foreignKeys = @Fk(columns = "clade_id", references = "clade(id)"),
        entity = CladeInfo.class)
final class CladeLowerBoundaryDbo implements Dbo {
    String cladeName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String eolNode;

    private static final Observer observer = Observer.forClass(CladeLowerBoundaryDbo.class);

    static CladeLowerBoundaryDbo from(CladeName cladeName, EolPageId node) {
        observer.arguments("from", i -> i
                .entityName(cladeName, "cladeName")
                .namedValue(node, "node"))
                .throwWhenInvalid();
        CladeLowerBoundaryDbo d = new CladeLowerBoundaryDbo();
        d.cladeName = NamedValues.value(cladeName);
        d.eolNode = NamedValues.value(node);
        return d;
    }

    EolPageId toEolPageId() {
        observer.state("toEolPageId", s -> s.observable(this, "row")).observe(Level.WARN);
        return EolPageId.of(eolNode);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(cladeName, "cladeName")
                .notBlank(eolNode, "eolNode")
                .maxLength(eolNode, CladeInfo.MAX_EOL_NODE_LENGTH, "eolNode");
    }
}
