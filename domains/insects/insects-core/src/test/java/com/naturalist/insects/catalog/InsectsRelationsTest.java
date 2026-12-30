package com.naturalist.insects.catalog;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.InsectCommand;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectSpeciesInfo;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.lifestage.EggStage;
import com.naturalist.insects.lifestage.InsectLifeStageQuery;
import com.naturalist.insects.lifestage.LarvaStage;
import com.naturalist.insects.lifestage.LifeStage;
import com.naturalist.insects.lifestage.StageChemistryRole;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.test.context.Wired;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InsectsRelations} over the JSON test catalog, wired from {@code InsectsCatalogTestContextInternal}.
 */
class InsectsRelationsTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectsRelations relations;
    @Wired
    InsectLifeStageQuery lifeStages;
    @Wired
    InsectCommand.SpeciesCommand speciesCommand;

    private static final EntityRef SWALLOWTAIL = new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));
    private static final EntityRef SYRPHIDAE = new EntityRef(new InsectsDomain(), InsectFamilyName.of("syrphidae"));

    @Test
    void domainIsInsects() {
        assertThat(relations.domain()).isEqualTo(new InsectsDomain());
    }

    @Test
    void relationsTouching_swallowtail_hasHostNectarAndArmour() {
        List<Relation> touching = relations.relationsTouching(Set.of(SWALLOWTAIL)).toList();

        List<Relation> eats = touching.stream().filter(r -> r.label().equals("larva eats")).toList();
        assertThat(eats).hasSize(1);
        assertThat(eats.getFirst().to()).isEqualTo(
                new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica")));
        assertThat(eats.getFirst().from()).isEqualTo(SWALLOWTAIL);
        assertThat(eats.getFirst().why()).isEqualTo(lifeStages.lifeStages()
                .getByName(LifeStageName.of(InsectSpeciesName.of("battus-philenor"), LifeStageKind.LARVA)).orElseThrow().description());
        List<Relation> nectar = touching.stream().filter(r -> r.label().equals("adult drinks nectar")).toList();
        assertThat(nectar).hasSize(6);
        Description adultText = lifeStages.lifeStages()
                .getByName(LifeStageName.of(InsectSpeciesName.of("battus-philenor"), LifeStageKind.ADULT)).orElseThrow().description();
        assertThat(nectar).allMatch(r -> adultText.equals(r.why()));
        List<Relation> armour = touching.stream().filter(r -> r.label().equals("stores as armour")).toList();
        assertThat(armour).hasSize(2);
        assertThat(armour).extracting(Relation::to).containsExactlyInAnyOrder(
                new EntityRef(new ChemistryDomain(), CompoundName.of("aristolochic-acid-i")),
                new EntityRef(new ChemistryDomain(), CompoundName.of("aristolochic-acid-ii")));
        assertThat(touching).allMatch(r -> r.inheritedFrom() == null);
    }

    @Test
    void armourWhy_isTheTextWrittenForIt() {
        Description written = lifeStages.lifeStages()
                .getByName(LifeStageName.of(InsectSpeciesName.of("battus-philenor"), LifeStageKind.LARVA)).orElseThrow()
                .chemistryRole().description();

        List<Relation> armour = relations.relationsTouching(Set.of(SWALLOWTAIL))
                .filter(r -> r.label().equals("stores as armour")).toList();

        assertThat(written).isNotNull();
        assertThat(armour).hasSize(2).allMatch(r -> written.equals(r.why()));
    }

    @Test
    void armourWhy_writtenOnTwoStages_isTheFirstInLifeOrder() {
        LifeStage larva = larva(StageChemistryRole.Role.ACQUISITION, text("larva armour"));
        LifeStage egg = egg(StageChemistryRole.Role.MATERNAL_TRANSFER, text("egg armour"));

        assertThat(InsectsRelations.armourWhy(List.of(larva, egg))).isEqualTo(text("egg armour"));
    }

    @Test
    void armourWhy_notWritten_isTheAcquiringStagesDescription() {
        LifeStage egg = egg(StageChemistryRole.Role.MATERNAL_TRANSFER, null);
        LifeStage larva = larva(StageChemistryRole.Role.ACQUISITION, null);

        assertThat(InsectsRelations.armourWhy(List.of(egg, larva))).isEqualTo(text("larva"));
    }

    @Test
    void armourWhy_notWrittenAndNoneAcquires_isTheFirstStagesDescription() {
        LifeStage larva = larva(StageChemistryRole.Role.RETENTION, null);
        LifeStage egg = egg(StageChemistryRole.Role.MATERNAL_TRANSFER, null);

        assertThat(InsectsRelations.armourWhy(List.of(larva, egg))).isEqualTo(text("egg"));
    }

    @Test
    void armourWhy_noStages_isRefused() {
        assertThatThrownBy(() -> InsectsRelations.armourWhy(List.of())).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void armourWhy_aStageWithoutAChemistryRole_isRefused() {
        LifeStage noRole = new EggStage(LifeStageName.of(SPECIES, LifeStageKind.EGG), SPECIES, real().phenology(),
                real().habitat(), null, text("egg"), null, null, null);

        assertThatThrownBy(() -> InsectsRelations.armourWhy(List.of(noRole)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("1 invariant violation");
    }

    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("test-armour-xx");

    private LifeStage egg(StageChemistryRole.Role role, @Nullable Description armour) {
        return new EggStage(LifeStageName.of(SPECIES, LifeStageKind.EGG), SPECIES, real().phenology(), real().habitat(),
                new StageChemistryRole(role, null, List.of(), armour), text("egg"), null, null, null);
    }

    private LifeStage larva(StageChemistryRole.Role role, @Nullable Description armour) {
        return new LarvaStage(LifeStageName.of(SPECIES, LifeStageKind.LARVA), SPECIES, real().phenology(), real().habitat(),
                new StageChemistryRole(role, null, List.of(), armour), text("larva"), null, List.of(), List.of(), null,
                null);
    }

    /** A stage of the catalogue, for the parts these tests say nothing about. */
    private LifeStage real() {
        return lifeStages.lifeStages()
                .getByName(LifeStageName.of(InsectSpeciesName.of("battus-philenor"), LifeStageKind.LARVA)).orElseThrow();
    }

    private static Description text(String words) {
        return new Description(words + " 1", words + " 2", words + " 3", words + " 4");
    }

    @Test
    void relationsTouching_dill_returnsFamilyAndGenusOwners() {
        EntityRef dill = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("anethum-graveolens"));

        List<Relation> touching = relations.relationsTouching(Set.of(dill)).toList();

        assertThat(touching).extracting(r -> r.from().displayLabel()).contains("syrphidae", "chrysoperla");
        assertThat(touching).allMatch(r -> r.to().equals(dill) && r.inheritedFrom() == null);
    }

    @Test
    void relationsTouching_speciesUnderGenus_inheritsItsNectarRelationsAsInherited() {
        // no catalogued species sits under a genus that owns links, so one is inserted under chrysoperla
        InsectSpeciesName lacewing = InsectSpeciesName.of("chrysoperla-inheritxx");
        speciesCommand.insert(new InsectSpeciesInfo(lacewing, InsectGenusName.of("chrysoperla"),
                TaxonomicSpecies.of("inheritxx"), new Description("a", "b", "c", "d"), Set.of(),
                null, null, null, null, null, null, null, null, null, null));
        EntityRef species = new EntityRef(new InsectsDomain(), lacewing);
        EntityRef genus = new EntityRef(new InsectsDomain(), InsectGenusName.of("chrysoperla"));
        Description adult = lifeStages.lifeStages()
                .getByName(LifeStageName.of(InsectGenusName.of("chrysoperla"), LifeStageKind.ADULT))
                .orElseThrow().description();

        List<Relation> touching = relations.relationsTouching(Set.of(species)).toList();

        assertThat(touching).isNotEmpty().allMatch(r -> r.from().equals(species));
        List<Relation> nectar = touching.stream().filter(r -> r.label().equals("adult drinks nectar")).toList();
        assertThat(nectar).hasSize(4).allMatch(r -> genus.equals(r.inheritedFrom()) && adult.equals(r.why()));
        assertThat(nectar).extracting(Relation::to).contains(
                new EntityRef(new PlantsDomain(), PlantSpeciesName.of("anethum-graveolens")));
    }

    @Test
    void describe_familyIsLabelledAndNotFocusable() {
        List<NodeSummary> summaries = relations.describe(Set.of(SYRPHIDAE, SWALLOWTAIL)).toList();

        NodeSummary family = summaries.stream().filter(s -> s.ref().equals(SYRPHIDAE)).findFirst().orElseThrow();
        assertThat(family.label()).isEqualTo("hoverfly (family Syrphidae)");
        assertThat(family.kind()).isEqualTo("insect");
        assertThat(family.focusable()).isFalse();
        NodeSummary species = summaries.stream().filter(s -> s.ref().equals(SWALLOWTAIL)).findFirst().orElseThrow();
        assertThat(species.focusable()).isTrue();
        assertThat(species.kind()).isEqualTo("insect");
        assertThat(species.scientificName()).isEqualTo("Battus philenor");
        assertThat(species.description()).isNotNull();
    }

    @Test
    void describe_carriesThePhotoOfEachEntry_noneWhenItHasNone() {
        List<NodeSummary> summaries = relations.describe(Set.of(SYRPHIDAE, SWALLOWTAIL)).toList();

        assertThat(summaries).filteredOn(s -> s.ref().equals(SWALLOWTAIL)).extracting(NodeSummary::photo)
                .containsExactly(PhotoId.of(UUID.fromString("019b2a00-0003-7000-8000-000000000003")));
        assertThat(summaries).filteredOn(s -> s.ref().equals(SYRPHIDAE)).extracting(NodeSummary::photo)
                .containsOnlyNulls();
    }

    @Test
    void describe_ignoresRefsOfOtherDomains() {
        EntityRef dill = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("anethum-graveolens"));

        assertThat(relations.describe(Set.of(dill))).isEmpty();
    }

    @Test
    void resolve_species_isPresent() {
        assertThat(relations.resolve("battus-philenor")).contains(SWALLOWTAIL);
    }

    @Test
    void resolve_family_isEmpty() {
        assertThat(relations.resolve("syrphidae")).isEmpty();
    }

    @Test
    void resolve_malformed_isEmpty() {
        assertThat(relations.resolve("Not A Slug")).isEmpty();
    }

    @Test
    void named_uncataloguedSpecies_isInsectSpeciesRef() {
        assertThat(relations.named("ochlodes-sylvanoides"))
                .contains(new EntityRef(new InsectsDomain(), InsectSpeciesName.of("ochlodes-sylvanoides")));
        assertThat(relations.named("Not A Slug")).isEmpty();
    }

    @Test
    void aBrokenRefBesideAGoodOne_stillAnswersForTheGoodOne() {
        EntityRef broken = new EntityRef(null, InsectSpeciesName.of("battus-philenor"));

        assertThat(relations.relationsTouching(Set.of(SWALLOWTAIL, broken)).toList())
                .isNotEmpty().allMatch(r -> r.from().equals(SWALLOWTAIL));
        assertThat(relations.describe(Set.of(SWALLOWTAIL, broken)).toList())
                .extracting(NodeSummary::ref).containsExactly(SWALLOWTAIL);
    }

    @Test
    void noSetOfRefs_answersNothingAndIsCounted() {
        assertThat(relations.relationsTouching(null)).isEmpty();
        assertThat(relations.describe(null)).isEmpty();

        assertThat(nte.counts().violations("InsectsRelations.relationsTouching.refs")).hasSize(1);
        assertThat(nte.counts().violations("InsectsRelations.describe.refs")).hasSize(1);
    }
}
