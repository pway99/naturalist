package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanOrder;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued vertebrate order, the top of this catalogue's Linnaean chain: Passeriformes (perching birds), Squamata
 * (lizards and snakes), Testudines (turtles). An animal known no further than its order has a permanent home here.
 * <p>
 * {@code group} says whether its animals are birds or reptiles. It is required: every family, genus and species below
 * takes it from here, so it is decided once.
 * <p>
 * {@code placedIn} names the deepest clade of the tree of life the order sits in ({@code aves}, {@code reptilia}), a
 * plain {@link CladeName} with no foreign key: whether a clade by that name exists is asked of library's
 * {@code TreeOfLifeQuery}. It is null while the placement is not known, never a guess.
 */
public record VertebrateOrder(
        VertebrateOrderName name,
        VertebrateGroup group,
        TaxonomicOrder order,
        Description description,
        Set<CommonName> commonNames,
        @Nullable CladeName placedIn,
        @Nullable EolPageId eolPage
) implements NamedEntity<VertebrateOrderName>, LinnaeanOrder {

    /** The longest taxonomic order the store holds (the {@code vertebrate_order.taxonomic_order} column). */
    public static final Integer MAX_ORDER_LENGTH = 128;

    public VertebrateOrder withDescription(Description value) {
        return new VertebrateOrder(name, group, order, value, commonNames, placedIn, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public VertebrateOrder withEolPage(@Nullable EolPageId value) {
        return new VertebrateOrder(name, group, order, description, commonNames, placedIn, value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .notNull(group, "group")
                .namedValue(order, "order")
                .maxLength(order, TaxonomicOrder::value, MAX_ORDER_LENGTH, "order")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .entityNameOrNull(placedIn, "placedIn")
                .namedValueOrNull(eolPage, "eolPage");
    }
}
