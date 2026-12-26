package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observation.OrganismImage;
import com.naturalist.test.context.Wired;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArachnidQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidQuery query;

    @Test
    void huntingStrategyOf_speciesWithoutOwnStrategy_takesItsFamilys() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.Species.MisumessusOblongus.name))
                .isEqualTo(Optional.of(HuntingStrategy.AMBUSH));
    }

    @Test
    void huntingStrategyOf_genus_takesItsFamilys() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name))
                .isEqualTo(Optional.of(HuntingStrategy.AMBUSH));
    }

    @Test
    void huntingStrategyOf_family_isItsOwn() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.ArachnidFamilies.Araneidae.name))
                .isEqualTo(Optional.of(HuntingStrategy.WEB_BUILDER));
    }

    @Test
    void huntingStrategyOf_order_isEmpty() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name)).isEmpty();
    }

    @Test
    void huntingStrategyOf_unknownSpecies_isEmpty() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.Species.NotFound.name)).isEmpty();
    }

    @Test
    void huntingStrategyOf_rejectsNull() {
        assertThatThrownBy(() -> query.huntingStrategyOf(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("rankName");
    }

    @Test
    void families_forOrderName_returnsTheFourSpiderFamilies() {
        assertThat(query.families().forOrderName(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name).stream())
                .extracting(ArachnidFamily::name)
                .containsExactlyInAnyOrder(
                        TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name,
                        TestArachnidsIdentifiers.ArachnidFamilies.Lycosidae.name,
                        TestArachnidsIdentifiers.ArachnidFamilies.Araneidae.name,
                        TestArachnidsIdentifiers.ArachnidFamilies.Salticidae.name);
    }

    @Test
    void genera_forFamilyName_returnsMisumessusUnderThomisidae() {
        assertThat(query.genera().forFamilyName(TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name).stream())
                .extracting(ArachnidGenus::name)
                .containsExactly(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name);
    }

    @Test
    void species_forGenusName_returnsTheGreenCrabSpider() {
        assertThat(query.species().forGenusName(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name).stream())
                .extracting(ArachnidSpecies::name)
                .containsExactly(TestArachnidsIdentifiers.Species.MisumessusOblongus.name);
    }

    @Test
    void images_forParentName_returnsTheSpeciesPhoto() {
        assertThat(query.images().forParentName(TestArachnidsIdentifiers.Species.MisumessusOblongus.name).stream())
                .hasSize(1);
    }

    @Test
    void images_forParentNames_areTheRanksOwnPhotosOnly() {
        assertThat(query.images().forParentNames(Set.of(
                TestArachnidsIdentifiers.Species.MisumessusOblongus.name,
                TestArachnidsIdentifiers.ArachnidFamilies.Salticidae.name)).stream())
                .isNotEmpty()
                .allSatisfy(image -> assertThat(image.parentName())
                        .isEqualTo(TestArachnidsIdentifiers.Species.MisumessusOblongus.name));
    }

    @Test
    void images_forParentNames_rejectsNull() {
        assertThatThrownBy(() -> query.images().forParentNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("parentNames");
    }

    @Test
    void images_forRankHierarchies_showsTheCrabSpiderOnTheChildCardAtEveryLevel() {
        ArachnidImageId crabSpider = TestArachnidsIdentifiers.Species.MisumessusOblongus.Images.GreenCrabSpider;

        assertThat(subtreePhotos(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name)).containsExactly(crabSpider);
        assertThat(subtreePhotos(TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name)).containsExactly(crabSpider);
        assertThat(subtreePhotos(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name)).containsExactly(crabSpider);
        assertThat(subtreePhotos(TestArachnidsIdentifiers.Species.MisumessusOblongus.name)).containsExactly(crabSpider);
    }

    @Test
    void images_forRankHierarchies_nestedRoots_photoGoesToTheNearestRoot() {
        ArachnidEntityCollections.ImageGallery gallery = query.images().forRankHierarchies(Set.of(
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name,
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name));

        assertThat(gallery.forEntity(TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name).stream()).hasSize(1);
        assertThat(gallery.forEntity(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name).stream()).isEmpty();
    }

    @Test
    void images_forRankHierarchies_rootsWithoutPhotosAreEmpty() {
        ArachnidEntityCollections.ImageGallery gallery = query.images().forRankHierarchies(Set.of(
                TestArachnidsIdentifiers.ArachnidOrders.Opiliones.name,
                TestArachnidsIdentifiers.ArachnidFamilies.Salticidae.name));

        assertThat(gallery.forEntity(TestArachnidsIdentifiers.ArachnidOrders.Opiliones.name).stream()).isEmpty();
        assertThat(gallery.forEntity(TestArachnidsIdentifiers.ArachnidFamilies.Salticidae.name).stream()).isEmpty();
    }

    @Test
    void images_forRankHierarchies_rejectsNull() {
        assertThatThrownBy(() -> query.images().forRankHierarchies(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("rankNames");
    }

    @Test
    void observations_getByName_findsTheSeededSighting() {
        assertThat(query.observations().getByName(TestArachnidsIdentifiers.FieldObservations.PatrickCrabSpider))
                .isPresent();
    }

    // ── What huntingStrategyOf reads is observed: an invalid or dangling record answers empty, counted ──

    @Test
    void huntingStrategyOf_invalidSpeciesRecord_isEmptyAndObserved() {
        ArachnidSpecies seeded = seededSpecies();
        ArachnidSpecies invalid = new ArachnidSpecies(seeded.name(), seeded.genusName(), null, seeded.description(),
                seeded.commonNames(), HuntingStrategy.WEB_BUILDER, seeded.sightingNotes(), null);

        assertThat(over(Map.of(invalid.name(), invalid), Map.of(), Map.of()).huntingStrategyOf(invalid.name())).isEmpty();
        assertWarned("ArachnidQueryImpl.huntingStrategyOf.species");
    }

    @Test
    void huntingStrategyOf_invalidGenusRecord_isEmptyAndObserved() {
        ArachnidGenus seeded = seededGenus();
        ArachnidGenus invalid = new ArachnidGenus(seeded.name(), seeded.familyName(), seeded.family(), null,
                seeded.description(), seeded.commonNames(), null);

        assertThat(over(Map.of(), Map.of(invalid.name(), invalid), Map.of(seededFamily().name(), seededFamily()))
                .huntingStrategyOf(invalid.name())).isEmpty();
        assertWarned("ArachnidQueryImpl.huntingStrategyOf.genus");
    }

    @Test
    void huntingStrategyOf_speciesWhoseGenusIsMissing_isEmptyAndObservedAsDangling() {
        ArachnidSpecies seeded = seededSpecies();

        assertThat(over(Map.of(seeded.name(), seeded), Map.of(), Map.of()).huntingStrategyOf(seeded.name())).isEmpty();
        assertWarned("ArachnidQueryImpl.huntingStrategyOf.genusFound");
    }

    @Test
    void huntingStrategyOf_invalidFamilyRecord_isEmptyAndObserved() {
        ArachnidFamily seeded = seededFamily();
        ArachnidFamily invalid = new ArachnidFamily(seeded.name(), seeded.orderName(), seeded.family(),
                seeded.description(), seeded.commonNames(), null, seeded.sightingNotes(), null);

        assertThat(over(Map.of(), Map.of(), Map.of(invalid.name(), invalid)).huntingStrategyOf(invalid.name())).isEmpty();
        assertWarned("ArachnidQueryImpl.huntingStrategyOf.family");
    }

    @Test
    void huntingStrategyOf_genusWhoseFamilyIsMissing_isEmptyAndObservedAsDangling() {
        ArachnidGenus seeded = seededGenus();

        assertThat(over(Map.of(), Map.of(seeded.name(), seeded), Map.of()).huntingStrategyOf(seeded.name())).isEmpty();
        assertWarned("ArachnidQueryImpl.huntingStrategyOf.familyFound");
    }

    @Test
    void huntingStrategyOf_unknownFamilyAskedFor_isEmptyAndNotCountedAsOurs() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.ArachnidFamilies.NotFound.name)).isEmpty();
        assertThat(nte.counts().violations()).isEmpty();
    }

    /** The photo ids a child card for {@code root} shows, asked with its siblings as the page asks. */
    private List<ArachnidImageId> subtreePhotos(ArachnidRankName root) {
        return query.images().forRankHierarchies(Set.of(root, TestArachnidsIdentifiers.ArachnidOrders.Opiliones.name))
                .forEntity(root).stream().map(OrganismImage::id).toList();
    }

    private void assertWarned(String name) {
        assertThat(nte.counts().violationsUnder(name)).isNotEmpty().extracting(ObserverCount::level).containsOnly("warn");
    }

    private ArachnidSpecies seededSpecies() {
        return query.species().getByName(TestArachnidsIdentifiers.Species.MisumessusOblongus.name).orElseThrow();
    }

    private ArachnidGenus seededGenus() {
        return query.genera().getByName(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name).orElseThrow();
    }

    private ArachnidFamily seededFamily() {
        return query.families().getByName(TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name).orElseThrow();
    }

    /** The query over records it is handed as they are, valid or not: what a store holding them would read. */
    private ArachnidQueryImpl over(Map<ArachnidSpeciesName, ArachnidSpecies> species,
                                   Map<ArachnidGenusName, ArachnidGenus> genera,
                                   Map<ArachnidFamilyName, ArachnidFamily> families) {
        return new ArachnidQueryImpl(query.orders(), reading(ArachnidQuery.FamilyQuery.class, families),
                reading(ArachnidQuery.GenusQuery.class, genera), reading(ArachnidQuery.SpeciesQuery.class, species),
                query.observations(), query.images(), query.eolPages());
    }

    /** A nested query answering {@code getByName} from {@code records}; it supports nothing else. */
    private static <Q> Q reading(Class<Q> type, Map<? extends EntityName, ?> records) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals("getByName")) {
                return Optional.ofNullable(records.get(args[0]));
            }
            throw new UnsupportedOperationException(method.getName());
        }));
    }
}
