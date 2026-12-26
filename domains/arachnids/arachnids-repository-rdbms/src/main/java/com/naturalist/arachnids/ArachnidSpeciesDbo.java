package com.naturalist.arachnids;

import com.naturalist.ddd.Enums;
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
import com.naturalist.taxonomy.TaxonomicSpecies;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link ArachnidSpecies} rank record — the bottom of the arachnid Linnaean chain. The
 * upward reference to the parent {@link ArachnidGenus} is stored as {@code genus_id} (FK-enforced); the
 * DBO carries the genus's {@code name} in {@link #genusName} for the mapper's JOIN projection (read)
 * and nested-select (write). The optional {@code huntingStrategy} is an enum name on a
 * {@code varchar(32)} column; {@code sightingNotes} is nullable text. The multi-valued {@code commonNames} become the
 * {@link ArachnidSpeciesCommonNameDbo} child table.
 */
@DboSchema(table = "arachnid_species", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "genus_id", references = "arachnid_genus(id)"),
        entity = ArachnidSpecies.class)
final class ArachnidSpeciesDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String genusName;     // JOIN projection (read) / nested-select key (write); stored as genus_id
    String epithet;
    String huntingStrategy;   // HuntingStrategy enum name, nullable
    String sightingNotes;     // nullable
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;
    String eolPageId;     // EOL page id, nullable (no FK)

    private static final Observer observer = Observer.forClass(ArachnidSpeciesDbo.class);

    static ArachnidSpeciesDbo from(ArachnidSpecies s) {
        observer.arguments("from", i -> i
                .namedEntity(s, "s"))
                .throwWhenInvalid();
        ArachnidSpeciesDbo d = new ArachnidSpeciesDbo();
        d.name = NamedValues.value(s.name());
        d.genusName = NamedValues.value(s.genusName());
        d.epithet = NamedValues.value(s.epithet());
        d.huntingStrategy = s.huntingStrategy() == null ? null : s.huntingStrategy().name();
        d.sightingNotes = s.sightingNotes();
        Description desc = s.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        d.eolPageId = s.eolPage() == null ? null : NamedValues.value(s.eolPage());
        return d;
    }

    ArachnidSpecies toEntity(Set<CommonName> commonNames) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<CommonName> commonNamesOrNone = methodObserver.arguments(i -> i
                .notNull(commonNames, "commonNames"))
                .observe(Level.WARN)
                .whenValid(() -> commonNames)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new ArachnidSpecies(
                ArachnidSpeciesName.of(name),
                ArachnidGenusName.of(genusName),
                TaxonomicSpecies.of(epithet),
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                commonNamesOrNone,
                huntingStrategy == null ? null : Enums.named(HuntingStrategy.class, huntingStrategy),
                sightingNotes, eolPageId == null ? null : EolPageId.of(eolPageId));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .kebabFormat(genusName, "genusName")
                .notBlank(epithet, "epithet")
                .maxLength(epithet, ArachnidSpecies.MAX_EPITHET_LENGTH, "epithet")
                .whenNotNull(huntingStrategy, h -> h
                        .maxLength(huntingStrategy, 32, "huntingStrategy")
                        .enumValue(huntingStrategy, HuntingStrategy.class, "huntingStrategy"))
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity")
                .namedValueOrNull(eolPageId == null ? null : EolPageId.of(eolPageId), "eolPageId");
    }
}
