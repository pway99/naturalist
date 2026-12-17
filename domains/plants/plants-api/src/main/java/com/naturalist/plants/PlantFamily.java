package com.naturalist.plants;

import com.naturalist.ddd.NamedEntity;
import org.jspecify.annotations.Nullable;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.LinnaeanFamily;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued plant family — the rank between {@link com.naturalist.taxonomy.TaxonomicOrder}
 * and {@link com.naturalist.plants.PlantGenus} in the Linnaean hierarchy.
 * <p>
 * Family-rank records are first-class catalog citizens, not placeholders for
 * unfinished species identifications. A naturalist who recognises a Lamiaceae
 * herb without resolving the genus has a permanent home for that observation
 * here. As identification firms, a {@code PlantGenus} record is added alongside
 * this family record, and eventually a {@link PlantSpecies} record alongside that —
 * the family record is never replaced or migrated.
 * <p>
 * Each family carries the four-level Durrell {@link Description}, locale-tagged
 * {@link CommonName}s for findability, and the family's place in the Linnaean
 * order/family hierarchy. The slug identity is derived from the family epithet;
 * vernacular names live in
 * {@code commonNames} and are findable but not authoritative.
 */
public record PlantFamily(
        PlantFamilyName name,
        PlantOrderName orderName,
        TaxonomicFamily family,
        Description description,
        Set<CommonName> commonNames,
        @Nullable EolPageId eolPage
) implements NamedEntity<PlantFamilyName>, LinnaeanFamily<PlantOrderName> {

    /** The longest taxonomic family the store holds (the {@code plant_family.taxonomic_family} column). */
    public static final Integer MAX_FAMILY_LENGTH = 128;

    public PlantFamily withDescription(Description value) {
        return new PlantFamily(name, orderName, family, value, commonNames, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public PlantFamily withEolPage(@Nullable EolPageId value) {
        return new PlantFamily(name, orderName, family, description, commonNames, value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityName(orderName, "orderName")
                .namedValue(family, "family")
                .maxLength(family, TaxonomicFamily::value, MAX_FAMILY_LENGTH, "family")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames");
    }
}
