package com.naturalist.chemistry.catalog;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityKind;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.LinkKind;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.compound.Compound;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.compound.CompoundQuery;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ChemistryRelations} over the JSON test catalog, wired from {@code ChemistryCatalogTestContextInternal}.
 */
class ChemistryRelationsTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ChemistryRelations relations;
    @Wired
    CompoundQuery compoundQuery;

    private static final EntityRef THYMOL = new EntityRef(new ChemistryDomain(), CompoundName.of("thymol"));
    private static final EntityRef APIGUARD = new EntityRef(new ChemistryDomain(), ProductName.of("apiguard"));
    private static final Relation APIGUARD_CONTAINS_THYMOL = new Relation(APIGUARD, LinkKind.CONTAINS, THYMOL, null, null);

    @Test
    void compound_reachedFromChemistry_resolvesAndDescribes() {
        Compound thymol = compoundQuery.compounds().getByName(CompoundName.of("thymol")).orElseThrow();

        assertThat(relations.resolve("thymol")).contains(THYMOL);
        List<NodeSummary> summaries = relations.describe(Set.of(THYMOL)).toList();

        assertThat(summaries).singleElement().satisfies(s -> {
            assertThat(s.ref()).isEqualTo(THYMOL);
            assertThat(s.kind()).isEqualTo(EntityKind.COMPOUND);
            assertThat(s.label()).isEqualTo(DisplayName.of(thymol.commonName()));
            assertThat(s.scientificName()).isEqualTo(ScientificName.of(thymol.classification().formula()));
            assertThat(s.description()).isNull();
            assertThat(s.focusable()).isTrue();
        });
    }

    @Test
    void product_resolvesAndDescribes() {
        assertThat(relations.resolve("apiguard")).contains(APIGUARD);

        assertThat(relations.describe(Set.of(APIGUARD))).singleElement().satisfies(s -> {
            assertThat(s.ref()).isEqualTo(APIGUARD);
            assertThat(s.kind()).isEqualTo(EntityKind.PRODUCT);
            assertThat(s.label()).isEqualTo(DisplayName.of("Apiguard (Véto-pharma)"));
            assertThat(s.scientificName()).isNull();
            assertThat(s.focusable()).isTrue();
        });
    }

    @Test
    void contains_isReachedFromEitherEndAndOnlyOnce() {
        assertThat(relations.domain()).isEqualTo(new ChemistryDomain());
        assertThat(relations.relationsTouching(Set.of(THYMOL))).containsExactly(APIGUARD_CONTAINS_THYMOL);
        assertThat(relations.relationsTouching(Set.of(APIGUARD))).containsExactly(APIGUARD_CONTAINS_THYMOL);
        assertThat(relations.relationsTouching(Set.of(THYMOL, APIGUARD))).containsExactly(APIGUARD_CONTAINS_THYMOL);
    }

    @Test
    void relationsTouching_noProductOrNothingAsked_isEmpty() {
        EntityRef aristolochicAcid = new EntityRef(new ChemistryDomain(), CompoundName.of("aristolochic-acid-i"));

        assertThat(relations.relationsTouching(Set.of(aristolochicAcid))).isEmpty();
        assertThat(relations.relationsTouching(Set.of())).isEmpty();
        assertThat(relations.relationsTouching(null)).isEmpty();
    }

    @Test
    void relationsTouching_aBrokenRefBesideAGoodOne_stillAnswersTheGoodOne() {
        EntityRef broken = new EntityRef(null, CompoundName.of("thymol"));

        assertThat(relations.relationsTouching(Set.of(THYMOL, broken))).containsExactly(APIGUARD_CONTAINS_THYMOL);
    }

    @Test
    void resolve_unknownOrMalformed_isEmpty() {
        assertThat(relations.resolve("unobtainium-oxide")).isEmpty();
        assertThat(relations.resolve("Not A Slug")).isEmpty();
    }

    @Test
    void named_uncataloguedCompound_isCompoundRef() {
        assertThat(relations.named("unobtainium-oxide"))
                .contains(new EntityRef(new ChemistryDomain(), CompoundName.of("unobtainium-oxide")));
        assertThat(relations.named("Not A Slug")).isEmpty();
    }

    @Test
    void describe_aBrokenRefBesideAGoodOne_stillDescribesTheGoodOne() {
        EntityRef broken = new EntityRef(null, CompoundName.of("thymol"));

        assertThat(relations.describe(Set.of(THYMOL, broken)).toList())
                .extracting(NodeSummary::ref).containsExactly(THYMOL);
    }
}
