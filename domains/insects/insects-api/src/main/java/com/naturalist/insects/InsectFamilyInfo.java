package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanFamily;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued insect family — the rank between {@link InsectOrderInfo} and
 * {@link com.naturalist.insects.InsectSpeciesInfo} in the Linnaean hierarchy.
 * <p>
 * Family-rank records are first-class catalog citizens, not placeholders for
 * unfinished species identifications. A naturalist who recognises a tachinid
 * fly without resolving the genus has a permanent home for that observation
 * here. As identification firms, an {@code InsectGenusInfo} record is added
 * alongside this family record, and eventually an {@code InsectSpeciesInfo} record
 * alongside that — the family record is never replaced or migrated.
 * <p>
 * Each family carries the four-level Durrell {@link Description}, locale-tagged
 * {@link CommonName}s for findability, and the family's place in the Linnaean
 * order/family hierarchy. The slug identity is derived from the family epithet
 * via {@link LinnaeanFamily#familySlug()}; vernacular names live in
 * {@code commonNames} and are findable but not authoritative.
 * <p>
 * Per-stage data lives on the {@link com.naturalist.insects.lifestage.LifeStage}
 * records keyed by {@code (name, stageKind)}, queried via
 * {@link com.naturalist.insects.lifestage.InsectLifeStageQuery}.
 */
public record InsectFamilyInfo(
        InsectFamilyName name,
        InsectOrderName orderName,
        TaxonomicFamily family,
        Description description,
        Set<CommonName> commonNames,
        @Nullable CladeName placedIn,
        @Nullable EolPageId eolPage
) implements NamedEntity<InsectFamilyName>, LinnaeanFamily<InsectOrderName> {

    public InsectFamilyInfo withDescription(Description value) {
        return new InsectFamilyInfo(name, orderName, family, value, commonNames, placedIn, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public InsectFamilyInfo withEolPage(@Nullable EolPageId value) {
        return new InsectFamilyInfo(name, orderName, family, description, commonNames, placedIn, value);
    }

    public InsectFamilyInfo withPlacedIn(@Nullable CladeName value) {
        return new InsectFamilyInfo(name, orderName, family, description, commonNames,
                value, eolPage);
    }

    /** True iff this family's order FK equals the given order name. */
    public boolean belongsToOrder(InsectOrderName orderName) {
        return Objects.equals(this.orderName, orderName);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityNameOrNull(placedIn, "placedIn")
                .entityName(orderName, "orderName")
                .namedValue(family, "family")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .isTrue(nameIsSlugOfFamily(), "nameIsSlugOfFamily");
    }

    /**
     * Whether {@code name} is the slug of the scientific name ({@code "lepidoptera"} from {@code "Lepidoptera"}),
     * by {@link #familySlug()}. True when either is null, or the epithet is invalid, which their own checks count.
     */
    private boolean nameIsSlugOfFamily() {
        return name == null || family == null || !family.isValid() || familySlug().equals(NamedValues.value(name));
    }

    /** The alphabetically first common name (ties broken by natural order), else the scientific name. */
    public String displayName() {
        Set<CommonName> names = commonNames == null ? Set.of() : commonNames;
        return names.stream().map(CommonName::label).filter(Objects::nonNull)
                .min(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
                .orElseGet(() -> family != null ? NamedValues.value(family) : name == null ? "" : NamedValues.value(name));
    }
}
