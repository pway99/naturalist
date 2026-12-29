package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.authority.eol.EolPageId;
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
import com.naturalist.taxonomy.TaxonomicGenus;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link VertebrateGenus} rank record. The upward reference to the parent
 * {@link VertebrateFamily} is stored as {@code family_id} (FK-enforced); the DBO carries the family's
 * {@code name} in {@link #familyName} for the mapper's JOIN projection (read) and nested-select
 * (write). Separately, the record carries a locally-redundant {@link TaxonomicFamily} epithet —
 * the {@code taxonomic_family} column — so a catalog chain check need not resolve the parent; that
 * is a distinct value from {@link #familyName} (the parent's slug). The {@code commonNames} become
 * the {@link VertebrateGenusCommonNameDbo} child table.
 */
@DboSchema(table = "vertebrate_genus", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "family_id", references = "vertebrate_family(id)"),
        entity = VertebrateGenus.class)
final class VertebrateGenusDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String familyName;    // JOIN projection (read) / nested-select key (write); stored as family_id
    String taxonomicFamily;
    String taxonomicGenus;
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;
    String eolPageId;     // EOL page id, nullable (no FK)

    private static final Observer observer = Observer.forClass(VertebrateGenusDbo.class);

    static VertebrateGenusDbo from(VertebrateGenus g) {
        observer.arguments("from", i -> i
                .namedEntity(g, "g"))
                .throwWhenInvalid();
        VertebrateGenusDbo d = new VertebrateGenusDbo();
        d.name = NamedValues.value(g.name());
        d.familyName = NamedValues.value(g.familyName());
        d.taxonomicFamily = NamedValues.value(g.family());
        d.taxonomicGenus = NamedValues.value(g.genus());
        Description desc = g.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        d.eolPageId = g.eolPage() == null ? null : NamedValues.value(g.eolPage());
        return d;
    }

    VertebrateGenus toEntity(Set<CommonName> commonNames) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<CommonName> commonNamesOrNone = methodObserver.arguments(i -> i
                .notNull(commonNames, "commonNames"))
                .observe(Level.WARN)
                .whenValid(() -> commonNames)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new VertebrateGenus(
                VertebrateGenusName.of(name),
                VertebrateFamilyName.of(familyName),
                TaxonomicFamily.of(taxonomicFamily),
                TaxonomicGenus.of(taxonomicGenus),
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                commonNamesOrNone, eolPageId == null ? null : EolPageId.of(eolPageId));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .kebabFormat(familyName, "familyName")
                .notBlank(taxonomicFamily, "taxonomicFamily")
                .maxLength(taxonomicFamily, VertebrateGenus.MAX_FAMILY_LENGTH, "taxonomicFamily")
                .notBlank(taxonomicGenus, "taxonomicGenus")
                .maxLength(taxonomicGenus, VertebrateGenus.MAX_GENUS_LENGTH, "taxonomicGenus")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity")
                .namedValueOrNull(eolPageId == null ? null : EolPageId.of(eolPageId), "eolPageId");
    }
}
