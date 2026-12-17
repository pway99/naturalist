package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanGenus;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued insect genus — the rank between {@link InsectFamilyInfo} and
 * {@link InsectSpeciesInfo} in the Linnaean hierarchy.
 * <p>
 * Genus-rank records are first-class catalog citizens — a naturalist who
 * recognises a {@code Halictus} sweat bee without resolving the species has
 * a permanent home for that observation here. As identification firms, an
 * {@link InsectSpeciesInfo} record is added alongside this genus record; the
 * genus record is never replaced or migrated.
 * <p>
 * The {@link #familyName} component is the upward typed reference to the
 * parent {@link InsectFamilyInfo}. When the order is needed for display, the
 * consumer resolves the parent family entity — the genus carries only the
 * direct family FK.
 * <p>
 * Per-stage data lives on the {@link com.naturalist.insects.lifestage.LifeStage}
 * records keyed by {@code (name, stageKind)}, queried via
 * {@link com.naturalist.insects.lifestage.InsectLifeStageQuery}.
 */
public record InsectGenusInfo(
        InsectGenusName name,
        InsectFamilyName familyName,
        TaxonomicGenus genus,
        Description description,
        Set<CommonName> commonNames,
        @Nullable CladeName placedIn,
        @Nullable EolPageId eolPage
) implements NamedEntity<InsectGenusName>, LinnaeanGenus<InsectFamilyName> {

    public InsectGenusInfo withDescription(Description value) {
        return new InsectGenusInfo(name, familyName, genus, value, commonNames, placedIn, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public InsectGenusInfo withEolPage(@Nullable EolPageId value) {
        return new InsectGenusInfo(name, familyName, genus, description, commonNames, placedIn, value);
    }

    public InsectGenusInfo withPlacedIn(@Nullable CladeName value) {
        return new InsectGenusInfo(name, familyName, genus, description, commonNames, value, eolPage);
    }

    /** True iff this genus's family FK equals the given family name. */
    public boolean belongsToFamily(InsectFamilyName familyName) {
        return Objects.equals(this.familyName, familyName);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityNameOrNull(placedIn, "placedIn")
                .entityName(familyName, "familyName")
                .namedValue(genus, "genus")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .isTrue(nameIsSlugOfGenus(), "nameIsSlugOfGenus");
    }

    /**
     * Whether {@code name} is the slug of the scientific name ({@code "lepidoptera"} from {@code "Lepidoptera"}),
     * by {@link #genusSlug()}. True when either is null, or the epithet is invalid, which their own checks count.
     */
    private boolean nameIsSlugOfGenus() {
        return name == null || genus == null || !genus.isValid() || genusSlug().equals(NamedValues.value(name));
    }

    /** The alphabetically first common name (ties broken by natural order), else the scientific name. */
    public String displayName() {
        Set<CommonName> names = commonNames == null ? Set.of() : commonNames;
        return names.stream().map(CommonName::label).filter(Objects::nonNull)
                .min(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
                .orElseGet(() -> genus != null ? NamedValues.value(genus) : name == null ? "" : NamedValues.value(name));
    }
}
