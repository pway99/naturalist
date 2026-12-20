package com.naturalist.clades;

import com.naturalist.authority.CitationName;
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
 * Persistence view of {@link CladeReference}, a surrogate-UUID entity. Its citation is a library slug, stored with no
 * FK (another domain's key). Its clade is the DB-enforced numeric {@code clade_id}; the DBO carries the clade's
 * {@code name}, which the mapper JOINs on read and nested-selects {@code clade.id} from on write. The table is also
 * unique on {@code (clade_id, citation_name)}: a clade names a citation once.
 */
@DboSchema(table = "clade_reference", primaryKey = "id",
        foreignKeys = @Fk(columns = "clade_id", references = "clade(id)"),
        entity = CladeReference.class)
final class CladeReferenceDbo implements Dbo {
    String id;            // the CladeReferenceId's UUID as text; the mapper casts it to uuid (::uuid)
    String clade;         // JOIN projection (read) / nested-select key (write); not a stored column
    String citationName;

    private static final Observer observer = Observer.forClass(CladeReferenceDbo.class);

    static CladeReferenceDbo from(CladeReference reference) {
        observer.arguments("from", i -> i.namedEntity(reference, "reference")).throwWhenInvalid();
        CladeReferenceDbo d = new CladeReferenceDbo();
        d.id = NamedValues.value(reference.id()).toString();
        d.clade = NamedValues.value(reference.clade());
        d.citationName = NamedValues.value(reference.citation());
        return d;
    }

    CladeReference toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return CladeReference.of(
                NamedValues.read(CladeReferenceId.class, id),
                CladeName.of(clade),
                CitationName.of(citationName));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .isTrue(NamedValues.read(CladeReferenceId.class, id) != null, "idIsUuid")
                .kebabFormat(clade, "clade")
                .kebabFormat(citationName, "citationName")
                .maxLength(citationName, 200, "citationName");
    }
}
