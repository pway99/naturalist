package com.naturalist.plants.catalog;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityKind;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.plants.GrowthHabit;
import com.naturalist.plants.LifeCycle;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantSpecies;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantSpeciesTestEntitySource;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.plants.management.PlantProgramName;
import com.naturalist.plants.management.PlantProgramQuery;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PlantsRelations} over the JSON test catalog, wired from {@code PlantsCatalogTestContextInternal}.
 */
class PlantsRelationsTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantsRelations relations;
    @Wired
    PlantProgramQuery programs;

    private static final PlantsDomain PLANTS = new PlantsDomain();
    private static final ChemistryDomain CHEMISTRY = new ChemistryDomain();
    private static final EntityRef PIPEVINE = new EntityRef(PLANTS, PlantSpeciesName.of("aristolochia-californica"));
    private static final EntityRef THYMOL = new EntityRef(CHEMISTRY, CompoundName.of("thymol"));
    private static final EntityRef THYMUS = new EntityRef(PLANTS, PlantGenusName.of("thymus"));

    @Test
    void domainIsPlants() {
        assertThat(relations.domain()).isEqualTo(PLANTS);
    }

    @Test
    void pipevine_makesBothAcids_andIsProtectedByTwoPrograms() {
        List<Relation> touching = relations.relationsTouching(Set.of(PIPEVINE)).toList();

        List<Relation> makes = touching.stream().filter(r -> r.label().equals("makes")).toList();
        assertThat(makes).extracting(Relation::to).containsExactlyInAnyOrder(
                new EntityRef(CHEMISTRY, CompoundName.of("aristolochic-acid-i")),
                new EntityRef(CHEMISTRY, CompoundName.of("aristolochic-acid-ii")));
        assertThat(makes).allMatch(r -> r.from().equals(PIPEVINE) && r.why() != null && r.inheritedFrom() == null);
        List<Relation> protectedBy = touching.stream().filter(r -> r.label().equals("protected by")).toList();
        assertThat(protectedBy).extracting(Relation::to).containsExactlyInAnyOrder(
                new EntityRef(PLANTS, PlantProgramName.of("pipevine-pesticide-exclusion")),
                new EntityRef(PLANTS, PlantProgramName.of("pipevine-larval-monitoring")));
        Description exclusion = programs.getByName(PlantProgramName.of("pipevine-pesticide-exclusion")).orElseThrow().description();
        assertThat(protectedBy).filteredOn(r -> r.to().displayLabel().equals("pipevine-pesticide-exclusion"))
                .singleElement().satisfies(r -> assertThat(r.why()).isEqualTo(exclusion));
        assertThat(protectedBy).allMatch(r -> r.from().equals(PIPEVINE) && r.inheritedFrom() == null);
        assertThat(touching).hasSize(4);
    }

    @Test
    void thymol_isMadeByTheGenusThymus() {
        List<Relation> touching = relations.relationsTouching(Set.of(THYMOL)).toList();

        assertThat(touching).singleElement().satisfies(r -> {
            assertThat(r.label()).isEqualTo("makes");
            assertThat(r.from()).isEqualTo(THYMUS);
            assertThat(r.to()).isEqualTo(THYMOL);
            assertThat(r.inheritedFrom()).isNull();
        });
    }

    @Test
    void program_asked_returnsItsPlantsLink() {
        EntityRef program = new EntityRef(PLANTS, PlantProgramName.of("pipevine-larval-monitoring"));

        List<Relation> touching = relations.relationsTouching(Set.of(program)).toList();

        assertThat(touching).anyMatch(r -> r.label().equals("protected by") && r.to().equals(program)
                && r.from().equals(PIPEVINE));
    }

    @Test
    void speciesUnderGenus_inheritsItsMakesRelation() {
        // no thyme species is catalogued, so one is inserted under thymus
        PlantSpeciesName thyme = PlantSpeciesName.of("thymus-inheritxx");
        nte.getNamed(PlantSpeciesTestEntitySource.class).insert(new PlantSpecies(thyme, PlantGenusName.of("thymus"),
                TaxonomicSpecies.of("inheritxx"), new Description("a", "b", "c", "d"), GrowthHabit.SHRUB,
                LifeCycle.PERENNIAL, Set.of(), Set.of(), null));
        EntityRef species = new EntityRef(PLANTS, thyme);

        List<Relation> touching = relations.relationsTouching(Set.of(species)).toList();

        assertThat(touching).singleElement().satisfies(r -> {
            assertThat(r.from()).isEqualTo(species);
            assertThat(r.label()).isEqualTo("makes");
            assertThat(r.to()).isEqualTo(THYMOL);
            assertThat(r.inheritedFrom()).isEqualTo(THYMUS);
        });
    }

    @Test
    void describe_speciesGenusAndProgram() {
        EntityRef program = new EntityRef(PLANTS, PlantProgramName.of("pipevine-pesticide-exclusion"));

        List<NodeSummary> summaries = relations.describe(Set.of(PIPEVINE, THYMUS, program, THYMOL)).toList();

        assertThat(summaries).hasSize(3);
        NodeSummary species = summaries.stream().filter(s -> s.ref().equals(PIPEVINE)).findFirst().orElseThrow();
        assertThat(species.kind()).isEqualTo(EntityKind.PLANT);
        assertThat(species.focusable()).isTrue();
        assertThat(species.scientificName()).isEqualTo(ScientificName.of("Aristolochia californica"));
        NodeSummary genus = summaries.stream().filter(s -> s.ref().equals(THYMUS)).findFirst().orElseThrow();
        assertThat(genus.kind()).isEqualTo(EntityKind.PLANT);
        assertThat(genus.focusable()).isFalse();
        assertThat(NamedValues.value(genus.label())).endsWith("(genus Thymus)");
        NodeSummary prog = summaries.stream().filter(s -> s.ref().equals(program)).findFirst().orElseThrow();
        assertThat(prog.kind()).isEqualTo(EntityKind.GARDEN_PROGRAM);
        assertThat(prog.label()).isEqualTo(DisplayName.of("Pipevine pesticide exclusion"));
        assertThat(prog.focusable()).isTrue();
        assertThat(prog.description()).isNotNull();
    }

    @Test
    void describe_carriesTheNewestPhotoOfEachEntry_noneWhenItHasNone() {
        EntityRef program = new EntityRef(PLANTS, PlantProgramName.of("pipevine-pesticide-exclusion"));
        EntityRef helianthus = new EntityRef(PLANTS, PlantGenusName.of("helianthus"));

        List<NodeSummary> summaries = relations.describe(Set.of(PIPEVINE, helianthus, THYMUS, program)).toList();

        // the pipevine has two photos, taken seconds apart
        assertThat(summaries).filteredOn(s -> s.ref().equals(PIPEVINE)).extracting(NodeSummary::photo)
                .containsExactly(PhotoId.of(UUID.fromString("019b2a00-2002-7000-8000-000000002002")));
        assertThat(summaries).filteredOn(s -> s.ref().equals(helianthus)).extracting(NodeSummary::photo)
                .containsExactly(PhotoId.of(UUID.fromString("019b2a00-2003-7000-8000-000000002003")));
        assertThat(summaries).filteredOn(s -> s.ref().equals(THYMUS) || s.ref().equals(program))
                .hasSize(2).extracting(NodeSummary::photo).containsOnlyNulls();
    }

    @Test
    void resolve_speciesThenProgram() {
        assertThat(relations.resolve("aristolochia-californica")).contains(PIPEVINE);
        assertThat(relations.resolve("pipevine-larval-monitoring"))
                .contains(new EntityRef(PLANTS, PlantProgramName.of("pipevine-larval-monitoring")));
        assertThat(relations.resolve("thymus")).isEmpty();
        assertThat(relations.resolve("Not A Slug")).isEmpty();
    }

    @Test
    void named_uncataloguedSpecies_isPlantSpeciesRef() {
        assertThat(relations.named("aesculus-californica"))
                .contains(new EntityRef(PLANTS, PlantSpeciesName.of("aesculus-californica")));
        assertThat(relations.named("Not A Slug")).isEmpty();
    }

    @Test
    void aBrokenRefBesideAGoodOne_stillAnswersForTheGoodOne() {
        EntityRef broken = new EntityRef(null, PlantSpeciesName.of("aristolochia-californica"));

        assertThat(relations.relationsTouching(Set.of(PIPEVINE, broken)).toList())
                .isNotEmpty().allMatch(r -> r.from().equals(PIPEVINE));
        assertThat(relations.describe(Set.of(PIPEVINE, broken)).toList())
                .extracting(NodeSummary::ref).containsExactly(PIPEVINE);
    }

    @Test
    void noSetOfRefs_answersNothingAndIsCounted() {
        assertThat(relations.relationsTouching(null)).isEmpty();
        assertThat(relations.describe(null)).isEmpty();

        assertThat(nte.counts().violations("PlantsRelations.relationsTouching.refs")).hasSize(1);
        assertThat(nte.counts().violations("PlantsRelations.describe.refs")).hasSize(1);
    }
}
