package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Observer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Behavioral contract for {@link EolTraitRepository.TraitRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002). The sample holds no page-valued trait (no CC0 or
 * CC-BY source has one), so the written entities here carry a {@link EolTraitValue.PageValue} and, when modified, a
 * {@link EolTraitValue.Measurement}: test code, not EOL data.
 */
interface EolTraitRepositoryTest extends EntityRepositoryTest<EolTraitName, EolTrait> {

    /** RO's "visits flowers of": the association the written entities use, added beside the sample's terms. */
    EolTermUri VISITS_FLOWERS_OF = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002622");

    @Override
    EolTraitRepository.TraitRepository repository();

    @Override
    default TestEntitySource<EolTraitName, EolTrait> source() {
        return db.getNamed(EolTraitTestEntitySource.class);
    }

    @Override
    default EolTraitName notFoundName() {
        return TestEolTraitIdentifiers.Traits.NotFound.name;
    }

    @Override
    default List<EolTraitName> knownEntityNames() {
        return List.of(
                TestEolTraitIdentifiers.Traits.ApisFirstAppearance.name,
                TestEolTraitIdentifiers.Traits.ApisDistribution.name);
    }

    /** The association term the written entities use as their predicate; a database adapter writes the same one. */
    static EolTerm visitsFlowersOf() {
        return new EolTerm(EolTermName.forUri(VISITS_FLOWERS_OF), VISITS_FLOWERS_OF, "visits flowers of",
                EolTerm.Kind.ASSOCIATION, Set.of());
    }

    @Override
    default EolTrait newEntity() {
        TestEntitySource<EolTermName, EolTerm> terms = db.getNamed(EolTermTestEntitySource.class);
        EolTerm predicate = visitsFlowersOf();
        if (terms.getByName(predicate.name()).isEmpty()) {
            terms.insert(predicate);
        }
        return pageValued(EolTraitName.fromTraitPk("R999-PK900000001"));
    }

    @Override
    default EolTrait ghostEntity() {
        // The update fails on the missing entity before any foreign key is checked.
        return pageValued(EolTraitName.fromTraitPk("R999-PK900000002"));
    }

    private static EolTrait pageValued(EolTraitName name) {
        return new EolTrait(
                name,
                TestEolTraitIdentifiers.Pages.ApisMellifera,
                TestEolTraitIdentifiers.Resources.GlobalBioticInteractions.name,
                VISITS_FLOWERS_OF,
                EolTraitValue.PageValue.of(EolPageId.of("1151806")),
                "Apis mellifera",
                "https://www.globalbioticinteractions.org",
                "Test citation, not EOL data",
                null,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                Set.of(EolTermUri.of("https://orcid.org/0000-0002-1825-0097")),
                Set.of(),
                List.of());
    }

    @Override
    default EolTrait modifiedEntity(EolTrait original) {
        Observer.forClass(EolTraitRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolTrait(
                original.name(),
                original.page(),
                original.resource(),
                original.predicate(),
                EolTraitValue.Measurement.of("12 mm", EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000016"),
                        new BigDecimal("1.2"), EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000015")),
                original.scientificName() + " modified",
                "https://example.org/modified",
                "Modified citation",
                "Modified method",
                "Modified remarks",
                "12",
                original.sex(),
                original.lifeStage(),
                original.statisticalMethod(),
                Set.of(EolTermUri.of("https://orcid.org/0000-0002-1825-0097")),
                original.contributors(),
                original.determinedBy(),
                List.of(TestEolTraitIdentifiers.Metadata.ApisDistributionReference.name));
    }
}
