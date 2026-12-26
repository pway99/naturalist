package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.InsectImageId;
import com.naturalist.insects.InsectObservationId;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.insects.InsectsTestContext;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantCommand;
import com.naturalist.plants.PlantImageId;
import com.naturalist.plants.PlantObservationId;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantQuery;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.plants.PlantsTestContext;
import com.naturalist.taxonomy.RankName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Moving the seeded pipevine photo over the real command and the real plant and insect receivers and
 * keepers: the one place they run together on the domains' own repositories, so the one place the N+1 gate sees every
 * read of a move. A second photo sits under the same observation, and stays.
 */
class RankPhotoMoveOverRealKeepersTest {

    private static final RankPhotoMover ADMIN = new RankPhotoMover(true, null);
    private static final PhotoId MOVED = photoId("019b2a00-2002-7000-8000-000000002002");
    private static final PhotoId OTHER = photoId("019b2a00-20ff-7000-8000-0000000020ff");
    private static final PlantSpeciesName PIPEVINE_NAME = PlantSpeciesName.of("aristolochia-californica");
    private static final PlantSpeciesName TOMATO_NAME = PlantSpeciesName.of("solanum-lycopersicum");
    private static final InsectSpeciesName SWALLOWTAIL_NAME = InsectSpeciesName.of("battus-philenor");
    private static final PlantSpeciesName OAK_NAME = PlantSpeciesName.of("quercus-agrifolia");
    private static final PlantOrderName SOLANALES_NAME = PlantOrderName.of("solanales");
    private static final InsectSpeciesName BEE_NAME = InsectSpeciesName.of("apis-mellifera");
    private static final InsectSpeciesName WASP_NAME = InsectSpeciesName.of("polistes-aurifer");
    private static final EntityRef PIPEVINE = new EntityRef(new PlantsDomain(), PIPEVINE_NAME);
    private static final EntityRef TOMATO = new EntityRef(new PlantsDomain(), TOMATO_NAME);
    private static final EntityRef SWALLOWTAIL = new EntityRef(new InsectsDomain(), SWALLOWTAIL_NAME);
    private static final SightedAs AS = new SightedAs(Instant.parse("2026-05-10T17:00:00Z"), "front yard",
            "Rose Marie");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private RankPhotoKeeper<?> plantKeeper;
    private OrganismImage<PlantImageId, PlantObservationId, PlantRankName> before;
    private OrganismImage<PlantImageId, PlantObservationId, PlantRankName> other;
    private OrganismObservation<PlantObservationId, PlantRankName> shared;

    @BeforeEach
    void handOverTheRealPorts() {
        IdentificationTestContextInternal context = nte.context(IdentificationTestContextInternal.class);
        context.fake(Clock.class, Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC));
        PlantsTestContext plantsContext = PlantsTestContext.create(nte);
        plantKeeper = plantsContext.rankPhotoKeeper();
        InsectsTestContext insectsContext = InsectsTestContext.create(nte);
        context.keepers(List.of(plantKeeper, insectsContext.rankPhotoKeeper()));
        context.receivers(List.of(plantsContext.identificationReceiver(), insectsContext.identificationReceiver()));
        before = plantImages(PIPEVINE_NAME, MOVED).getFirst();
        shared = plants().observations().getByName(before.observationId()).orElseThrow();
        other = new OrganismImage<>(PlantImageId.create(), PIPEVINE_NAME, before.dateAdded(), OTHER, shared.id());
        nte.get(PlantCommand.class).images().insert(other);
    }

    @Test
    void move_toAnotherPlant() {
        assertThat(move(TOMATO)).isEqualTo(TOMATO);

        assertOldRankKeepsTheOtherPhoto();
        assertMovedToTheTomato();
    }

    @Test
    void move_toAnInsect() {
        assertThat(move(SWALLOWTAIL)).isEqualTo(SWALLOWTAIL);

        assertOldRankKeepsTheOtherPhoto();
        assertMovedToTheSwallowtail();
    }

    @Test
    void move_toAnotherPlant_again_leavesOneImage() {
        move(TOMATO);

        assertThat(move(TOMATO)).isEqualTo(TOMATO);

        assertOldRankKeepsTheOtherPhoto();
        assertMovedToTheTomato();
    }

    @Test
    void move_toAnInsect_again_leavesOneImage() {
        move(SWALLOWTAIL);

        assertThat(move(SWALLOWTAIL)).isEqualTo(SWALLOWTAIL);

        assertOldRankKeepsTheOtherPhoto();
        assertMovedToTheSwallowtail();
    }

    /** A remove that failed left the photo on both pages; the same move takes it off the old one. */
    @Test
    void move_toAnotherPlant_whenThePhotoIsOnBothPages_finishesTheMove() {
        plantKeeper.keep(new RankPhoto(TOMATO, MOVED, before.dateAdded(), new RankPhoto.Sighted(shared.observedBy(),
                AS.observedOn(), AS.location(), AS.notes())));

        assertThat(move(TOMATO)).isEqualTo(TOMATO);

        assertOldRankKeepsTheOtherPhoto();
        assertMovedToTheTomato();
    }

    @Test
    void move_toThePageOfACataloguedInsect() {
        assertThat(moveToPage("1045608").name()).isEqualTo(BEE_NAME);

        assertThat(insectImages(BEE_NAME)).hasSize(1);
        assertOldRankKeepsTheOtherPhoto();
    }

    @Test
    void move_toThePageOfACataloguedPlantOrder() {
        assertThat(moveToPage("4430").name()).isEqualTo(SOLANALES_NAME);

        assertThat(plantImages(SOLANALES_NAME, MOVED)).hasSize(1);
        assertOldRankKeepsTheOtherPhoto();
    }

    @Test
    void move_toThePageOfAPlantNotCatalogued_createsIt() {
        EntityRef oak = moveToPage("1151806");

        assertThat(oak.name()).isEqualTo(OAK_NAME);
        assertThat(plants().species().getByName(OAK_NAME)).isPresent();
        assertThat(plantImages(OAK_NAME, MOVED)).hasSize(1);
        assertOldRankKeepsTheOtherPhoto();
    }

    @Test
    void move_toThePageOfAnInsectNotCatalogued_createsIt() {
        assertThat(moveToPage("985049").name()).isEqualTo(WASP_NAME);

        assertThat(insectImages(WASP_NAME)).hasSize(1);
        assertOldRankKeepsTheOtherPhoto();
    }

    private EntityRef move(EntityRef to) {
        return move(new RankPhotoTarget.Organism(to));
    }

    private EntityRef moveToPage(String page) {
        return move(new RankPhotoTarget.Page(CorrectionLinks.parse(page)));
    }

    private EntityRef move(RankPhotoTarget to) {
        return nte.get(RankPhotoCommand.class).reidentify(ADMIN, PIPEVINE, MOVED, to, found -> AS);
    }

    private void assertOldRankKeepsTheOtherPhoto() {
        assertThat(plantImages(PIPEVINE_NAME, MOVED)).isEmpty();
        assertThat(plantImages(PIPEVINE_NAME, OTHER)).containsExactly(other);
        assertThat(plants().observations().getByName(shared.id())).contains(shared);
    }

    private void assertMovedToTheTomato() {
        assertThat(plantImages(TOMATO_NAME, MOVED)).singleElement().satisfies(image -> {
            assertThat(image.dateAdded()).isEqualTo(before.dateAdded());
            assertThat(image.observationId()).isNotNull().isNotEqualTo(shared.id());
            assertNewSighting(plants().observations().getByName(image.observationId()).orElseThrow());
        });
    }

    private void assertMovedToTheSwallowtail() {
        InsectQuery insects = nte.get(InsectQuery.class);
        assertThat(insectImages(SWALLOWTAIL_NAME))
                .singleElement().satisfies(image -> {
            assertThat(image.dateAdded()).isEqualTo(before.dateAdded());
            assertNewSighting(insects.observations().getByName(image.observationId()).orElseThrow());
        });
    }

    private <R extends RankName> void assertNewSighting(OrganismObservation<?, R> sighting) {
        NaturalistName observer = shared.observedBy();
        assertThat(sighting.observedBy()).isEqualTo(observer);
        assertThat(sighting.observedOn()).isEqualTo(AS.observedOn());
        assertThat(sighting.location()).isEqualTo(AS.location());
        assertThat(sighting.notes()).isEqualTo(AS.notes());
        assertThat(sighting.area()).isNull();
        assertThat(sighting.identification()).isNull();
    }

    private PlantQuery plants() {
        return nte.get(PlantQuery.class);
    }

    private List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> plantImages(PlantRankName rank,
                                                                                             PhotoId photo) {
        return plants().images().forParentName(rank).stream().filter(image -> photo.equals(image.photo())).toList();
    }

    private List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> insectImages(InsectRankName rank) {
        return nte.get(InsectQuery.class).images().forParentName(rank).stream()
                .filter(image -> MOVED.equals(image.photo()))
                .toList();
    }

    private static PhotoId photoId(String value) {
        return PhotoId.of(UUID.fromString(value));
    }
}
