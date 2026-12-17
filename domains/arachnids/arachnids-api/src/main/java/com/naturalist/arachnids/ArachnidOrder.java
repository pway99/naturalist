package com.naturalist.arachnids;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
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
 * A catalogued arachnid order — the top of the arachnid-side Linnaean chain, above
 * {@link ArachnidFamily}: Araneae (spiders), Opiliones (harvestmen), Acari (mites) and
 * Pseudoscorpiones.
 * <p>
 * Order-rank records are first-class catalog citizens, not lookup rows. A naturalist who
 * recognises a harvestman — one fused body, long legs — without resolving the family has
 * a permanent home for that observation here, and the record is never replaced as
 * identification firms; an {@code ArachnidFamily} is added alongside it.
 * <p>
 * Its practical job is anchoring the chain: with {@code ArachnidOrder} in place every rung
 * references its parent, and every rank fixture can declare a foreign key.
 * <p>
 * {@code placedIn} names the deepest clade of the rank-free phylogenetic tree the order sits in (Arachnida,
 * today), a plain {@link CladeName} with no foreign key: whether a clade by that name exists is the reader's
 * question, asked of library's {@code TreeOfLifeQuery}. Like plants, <b>arachnids
 * attach the clade axis here and nowhere lower</b>: a family, genus or species resolves
 * its clade transitively by walking up to its order, so a per-rank {@code placedIn} would
 * only replicate the order's value and invite drift. The reference is {@link Nullable}: an
 * order whose placement is genuinely uncertain carries {@code null} rather than a
 * fabricated node.
 * <p>
 * Whereas {@link ArachnidFamily} carries the {@link HuntingStrategy}, an order carries
 * none: an order spans too many ways of making a living for one strategy to be true of
 * it.
 */
public record ArachnidOrder(
        ArachnidOrderName name,
        TaxonomicOrder order,
        Description description,
        Set<CommonName> commonNames,
        @Nullable CladeName placedIn,
        @Nullable EolPageId eolPage
) implements NamedEntity<ArachnidOrderName>, LinnaeanOrder {

    /** The longest taxonomic order the store holds (the {@code arachnid_order.taxonomic_order} column). */
    public static final Integer MAX_ORDER_LENGTH = 128;

    public ArachnidOrder withDescription(Description value) {
        return new ArachnidOrder(name, order, value, commonNames, placedIn, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public ArachnidOrder withEolPage(@Nullable EolPageId value) {
        return new ArachnidOrder(name, order, description, commonNames, placedIn, value);
    }

    public ArachnidOrder withPlacedIn(@Nullable CladeName value) {
        return new ArachnidOrder(name, order, description, commonNames, value, eolPage);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .namedValue(order, "order")
                .maxLength(order, TaxonomicOrder::value, MAX_ORDER_LENGTH, "order")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .entityNameOrNull(placedIn, "placedIn");
    }
}
