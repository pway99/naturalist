package com.naturalist.chemistry.compound;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

// id is unwrapped to its String form (like EntityName -> String): MyBatis has no UUID type
// handler, and the ACL forbids adding one, so the mapper casts the text to uuid in SQL (::uuid).

/**
 * Persistence view of {@link CompoundDepiction} — the first surrogate-key entity to persist:
 * an {@code Entity<DepictionId>} whose UUIDv7 identity stores as a native {@code uuid} column.
 * Its reference to the compound is the DB-enforced numeric {@code compound_id}; the DBO carries
 * the compound's {@code name}, which the mapper JOINs to project on read and nested-selects
 * {@code compound.id} from on write — so no name is persisted on this row and nothing can drift.
 */
@DboSchema(table = "compound_depiction", primaryKey = "id",
        foreignKeys = @Fk(columns = "compound_id", references = "compound(id)"),
        entity = CompoundDepiction.class)
final class CompoundDepictionDbo implements Dbo {
    String id;            // the DepictionId's UUID as text; the mapper casts it to uuid (::uuid)
    String compoundName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String smiles;
    String note;

    private static final Observer observer = Observer.forClass(CompoundDepictionDbo.class);

    static CompoundDepictionDbo from(CompoundDepiction depiction) {
        observer.arguments("from", i -> i
                .namedEntity(depiction, "depiction"))
                .throwWhenInvalid();
        CompoundDepictionDbo d = new CompoundDepictionDbo();
        d.id = NamedValues.value(depiction.id()).toString();
        d.compoundName = NamedValues.value(depiction.compoundName());
        d.smiles = depiction.smiles();
        d.note = depiction.note();
        return d;
    }

    CompoundDepiction toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new CompoundDepiction(
                NamedValues.read(DepictionId.class, id),
                CompoundName.of(compoundName),
                smiles,
                note);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .isTrue(NamedValues.read(DepictionId.class, id) != null, "idIsUuid")
                .kebabFormat(compoundName, "compoundName")
                .notBlank(smiles, "smiles")
                .maxLength(smiles, CompoundDepiction.MAX_SMILES_LENGTH, "smiles")
                .notBlank(note, "note");
    }
}
