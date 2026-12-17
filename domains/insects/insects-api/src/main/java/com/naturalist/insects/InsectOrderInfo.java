package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanOrder;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued insect order — the topmost rank within Class Insecta.
 * <p>
 * Order-rank records are first-class catalog citizens. A naturalist who
 * recognises a dipteran without resolving the family has a permanent home
 * for that observation here. As identification firms, an {@link InsectFamilyInfo}
 * record is added alongside this order record; the order record is never
 * replaced or migrated.
 * <p>
 * Order is the root of the hierarchy within the insects domain — it carries
 * no parent FK. {@link #order} is the proper-cased Linnaean epithet
 * (e.g., {@code "Diptera"}). The slug identity is derived mechanically
 * from the epithet via {@link LinnaeanOrder#orderSlug()}.
 * <p>
 * Per-stage data lives on the {@link com.naturalist.insects.lifestage.LifeStage}
 * records keyed by {@code (name, stageKind)}, queried via
 * {@link com.naturalist.insects.lifestage.InsectLifeStageQuery}.
 */
public record InsectOrderInfo(
        InsectOrderName name,
        TaxonomicOrder order,
        Description description,
        Set<CommonName> commonNames,
        @Nullable CladeName placedIn,
        @Nullable EolPageId eolPage
) implements NamedEntity<InsectOrderName>, LinnaeanOrder {

    public InsectOrderInfo withDescription(Description value) {
        return new InsectOrderInfo(name, order, value, commonNames, placedIn, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public InsectOrderInfo withEolPage(@Nullable EolPageId value) {
        return new InsectOrderInfo(name, order, description, commonNames, placedIn, value);
    }

    public InsectOrderInfo withPlacedIn(@Nullable CladeName value) {
        return new InsectOrderInfo(name, order, description, commonNames,
                value, eolPage);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityNameOrNull(placedIn, "placedIn")
                .namedValue(order, "order")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .isTrue(nameIsSlugOfOrder(), "nameIsSlugOfOrder");
    }

    /**
     * Whether {@code name} is the slug of the scientific name ({@code "lepidoptera"} from {@code "Lepidoptera"}),
     * by {@link #orderSlug()}. True when either is null, or the epithet is invalid, which their own checks count.
     */
    private boolean nameIsSlugOfOrder() {
        return name == null || order == null || !order.isValid() || orderSlug().equals(NamedValues.value(name));
    }

    /** The alphabetically first common name (ties broken by natural order), else the scientific name. */
    public String displayName() {
        Set<CommonName> names = commonNames == null ? Set.of() : commonNames;
        return names.stream().map(CommonName::label).filter(Objects::nonNull)
                .min(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
                .orElseGet(() -> order != null ? NamedValues.value(order) : name == null ? "" : NamedValues.value(name));
    }
}
