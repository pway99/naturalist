package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanFamily;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued vertebrate family, between {@link VertebrateOrder} and {@link VertebrateGenus}. An animal known no
 * further than its family (a woodpecker, a pit viper) has a permanent home here.
 * <p>
 * {@code placedIn} is set only where a clade narrower than the order's says something the order cannot. Today that is
 * the snakes: lizards and snakes share the order Squamata, so a snake family names {@code serpentes}. Null means the
 * family takes its order's placement, and for a family of Squamata, that nobody has said yet whether it is a snake's.
 */
public record VertebrateFamily(
        VertebrateFamilyName name,
        VertebrateOrderName orderName,
        TaxonomicFamily family,
        Description description,
        Set<CommonName> commonNames,
        @Nullable CladeName placedIn,
        @Nullable EolPageId eolPage
) implements NamedEntity<VertebrateFamilyName>, LinnaeanFamily<VertebrateOrderName> {

    /** The longest taxonomic family the store holds (the {@code vertebrate_family.taxonomic_family} column). */
    public static final Integer MAX_FAMILY_LENGTH = 128;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .entityName(orderName, "orderName")
                .namedValue(family, "family")
                .maxLength(family, TaxonomicFamily::value, MAX_FAMILY_LENGTH, "family")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .entityNameOrNull(placedIn, "placedIn")
                .namedValueOrNull(eolPage, "eolPage");
    }
}
