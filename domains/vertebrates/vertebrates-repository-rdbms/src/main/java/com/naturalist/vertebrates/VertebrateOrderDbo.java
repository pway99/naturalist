package com.naturalist.vertebrates;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.TaxonomicOrder;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link VertebrateOrder} rank record — the top of the vertebrate Linnaean chain, so
 * it carries no upward foreign key. The 1:1 scalars ({@code taxonomic_order}, the four-column
 * Durrell {@link Description}) flatten onto columns here; the multi-valued {@code commonNames}
 * become the {@link VertebrateOrderCommonNameDbo} child table, loaded in one batched query.
 *
 * <p>{@code placedIn} is a nullable clade name ({@code placed_in}, no FK), mapped as stored: only its form
 * is checked here; whether a clade by that name exists is the reader's question. An order of genuinely
 * uncertain placement stores {@code null} rather than a fabricated node.
 * Fields are camelCase; MyBatis translates the snake_case columns across on read
 * ({@code taxonomic_order} → {@code taxonomicOrder}). {@code id} is a DB-generated identity,
 * populated on insert and never surfaced in the domain.
 */
@DboSchema(table = "vertebrate_order", primaryKey = "id", unique = {"name"}, entity = VertebrateOrder.class)
final class VertebrateOrderDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String vertebrateGroup;   // VertebrateGroup enum name
    String taxonomicOrder;
    String placedIn;      // clade name, nullable (no FK)
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;
    String eolPageId;     // EOL page id, nullable (no FK)

    private static final Observer observer = Observer.forClass(VertebrateOrderDbo.class);

    static VertebrateOrderDbo from(VertebrateOrder o) {
        observer.arguments("from", i -> i
                .namedEntity(o, "o"))
                .throwWhenInvalid();
        VertebrateOrderDbo d = new VertebrateOrderDbo();
        d.name = NamedValues.value(o.name());
        d.vertebrateGroup = o.group().name();
        d.taxonomicOrder = NamedValues.value(o.order());
        d.placedIn = o.placedIn() == null ? null : NamedValues.value(o.placedIn());
        Description desc = o.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        d.eolPageId = o.eolPage() == null ? null : NamedValues.value(o.eolPage());
        return d;
    }

    VertebrateOrder toEntity(Set<CommonName> commonNames) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<CommonName> commonNamesOrNone = methodObserver.arguments(i -> i
                .notNull(commonNames, "commonNames"))
                .observe(Level.WARN)
                .whenValid(() -> commonNames)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new VertebrateOrder(
                VertebrateOrderName.of(name),
                Enums.named(VertebrateGroup.class, vertebrateGroup),
                TaxonomicOrder.of(taxonomicOrder),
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
                .notBlank(vertebrateGroup, "vertebrateGroup")
                .maxLength(vertebrateGroup, 16, "vertebrateGroup")
                .enumValue(vertebrateGroup, VertebrateGroup.class, "vertebrateGroup")
                .notBlank(taxonomicOrder, "taxonomicOrder")
                .maxLength(taxonomicOrder, VertebrateOrder.MAX_ORDER_LENGTH, "taxonomicOrder")
                .entityNameOrNull(placedIn == null ? null : CladeName.of(placedIn), "placedIn")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity")
                .namedValueOrNull(eolPageId == null ? null : EolPageId.of(eolPageId), "eolPageId");
    }
}
