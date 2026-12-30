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
 * {@code placedIn} is set only where the order's placement leaves something unsaid. Today that is the order Squamata, which
 * lizards and snakes share: a snake family names {@code serpentes}, and a lizard family {@code reptilia}, since the tree of
 * life has no clade for lizards. Null means the family takes its order's placement, and for a family of Squamata, that
 * nobody has said yet whether it is a snake's, so no page calls it a lizard's.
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

    public VertebrateFamily withDescription(Description value) {
        return new VertebrateFamily(name, orderName, family, value, commonNames, placedIn, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public VertebrateFamily withEolPage(@Nullable EolPageId value) {
        return new VertebrateFamily(name, orderName, family, description, commonNames, placedIn, value);
    }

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
