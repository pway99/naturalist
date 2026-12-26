package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.taxonomy.TaxonomicGenus;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link InsectGenusInfo} rank record. The upward reference to the parent
 * {@link InsectFamilyInfo} is stored as {@code family_id} (FK-enforced); the DBO carries the family's
 * {@code name} in {@link #familyName} for the mapper's JOIN projection (read) and nested-select
 * (write). Unlike the plant genus, the insect genus carries no redundant {@code taxonomic_family}
 * epithet — only its own {@link TaxonomicGenus} in the {@code taxonomic_genus} column; the order is
 * reached by resolving the parent family. The {@code commonNames} become the
 * {@link InsectGenusCommonNameDbo} child table.
 *
 * <p>{@code placedIn} is a nullable clade name ({@code placed_in}, no FK), mapped as stored: only its form
 * is checked here; whether a clade by that name exists is the reader's question. {@code id} is a DB-generated identity.
 */
@DboSchema(table = "insect_genus", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "family_id", references = "insect_family(id)"),
        entity = InsectGenusInfo.class)
final class InsectGenusDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String familyName;    // JOIN projection (read) / nested-select key (write); stored as family_id
    String taxonomicGenus;
    String placedIn;      // clade name, nullable (no FK)
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;
    String eolPageId;     // EOL page id, nullable (no FK)

    private static final Observer observer = Observer.forClass(InsectGenusDbo.class);

    static InsectGenusDbo from(InsectGenusInfo genus) {
        observer.arguments("from", i -> i
                .namedEntity(genus, "genus"))
                .throwWhenInvalid();
        InsectGenusDbo d = new InsectGenusDbo();
        d.name = NamedValues.value(genus.name());
        d.familyName = NamedValues.value(genus.familyName());
        d.taxonomicGenus = NamedValues.value(genus.genus());
        d.placedIn = genus.placedIn() == null ? null : NamedValues.value(genus.placedIn());
        Description desc = genus.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        d.eolPageId = genus.eolPage() == null ? null : NamedValues.value(genus.eolPage());
        return d;
    }

    InsectGenusInfo toEntity(Set<CommonName> commonNames) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<CommonName> commonNamesOrNone = methodObserver.arguments(i -> i
                .notNull(commonNames, "commonNames"))
                .observe(Level.WARN)
                .whenValid(() -> commonNames)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new InsectGenusInfo(
                InsectGenusName.of(name),
                InsectFamilyName.of(familyName),
                TaxonomicGenus.of(taxonomicGenus),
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
                .kebabFormat(familyName, "familyName")
                .notBlank(taxonomicGenus, "taxonomicGenus")
                .maxLength(taxonomicGenus, 128, "taxonomicGenus")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity")
                .namedValueOrNull(eolPageId == null ? null : EolPageId.of(eolPageId), "eolPageId")
                .entityNameOrNull(placedIn == null ? null : CladeName.of(placedIn), "placedIn");
    }
}
