package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.taxonomy.TaxonomicFamily;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link InsectFamilyInfo} rank record. Its upward reference to the parent
 * {@link InsectOrderInfo} is stored as the numeric {@code order_id} (FK-enforced); the DBO carries the
 * order's {@code name} in {@link #orderName} — the mapper JOINs {@code insect_order} to project it on
 * read and nested-selects {@code insect_order.id} from it on write, so the name never persists on this
 * table and cannot drift from the FK. The multi-valued {@code commonNames} become the
 * {@link InsectFamilyCommonNameDbo} child table, loaded in one batched query.
 *
 * <p>{@code placedIn} is a nullable clade name ({@code placed_in}, no FK), mapped as stored: only its form
 * is checked here; whether a clade by that name exists is the reader's question. Fields are camelCase; MyBatis translates snake_case columns across on read
 * ({@code taxonomic_family} → {@code taxonomicFamily}). {@code id} is a DB-generated identity.
 */
@DboSchema(table = "insect_family", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "order_id", references = "insect_order(id)"),
        entity = InsectFamilyInfo.class)
final class InsectFamilyDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String orderName;     // JOIN projection (read) / nested-select key (write); stored as order_id
    String taxonomicFamily;
    String placedIn;      // clade name, nullable (no FK)
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;
    String eolPageId;     // EOL page id, nullable (no FK)

    private static final Observer observer = Observer.forClass(InsectFamilyDbo.class);

    static InsectFamilyDbo from(InsectFamilyInfo family) {
        observer.arguments("from", i -> i
                .namedEntity(family, "family"))
                .throwWhenInvalid();
        InsectFamilyDbo d = new InsectFamilyDbo();
        d.name = NamedValues.value(family.name());
        d.orderName = NamedValues.value(family.orderName());
        d.taxonomicFamily = NamedValues.value(family.family());
        d.placedIn = family.placedIn() == null ? null : NamedValues.value(family.placedIn());
        Description desc = family.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        d.eolPageId = family.eolPage() == null ? null : NamedValues.value(family.eolPage());
        return d;
    }

    InsectFamilyInfo toEntity(Set<CommonName> commonNames) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<CommonName> commonNamesOrNone = methodObserver.arguments(i -> i
                .notNull(commonNames, "commonNames"))
                .observe(Level.WARN)
                .whenValid(() -> commonNames)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new InsectFamilyInfo(
                InsectFamilyName.of(name),
                InsectOrderName.of(orderName),
                TaxonomicFamily.of(taxonomicFamily),
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                commonNamesOrNone,
                placedIn == null ? null : CladeName.of(placedIn), eolPageId == null ? null : EolPageId.of(eolPageId));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .kebabFormat(orderName, "orderName")
                .notBlank(taxonomicFamily, "taxonomicFamily")
                .maxLength(taxonomicFamily, 128, "taxonomicFamily")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity")
                .namedValueOrNull(eolPageId == null ? null : EolPageId.of(eolPageId), "eolPageId")
                .entityNameOrNull(placedIn == null ? null : CladeName.of(placedIn), "placedIn");
    }
}
