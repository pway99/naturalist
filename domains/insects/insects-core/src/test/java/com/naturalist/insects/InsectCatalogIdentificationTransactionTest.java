package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.OrganismFeatureView;
import com.naturalist.taxonomy.TaxonomicClassification;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

class InsectCatalogIdentificationTransactionTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery query;
    @Wired
    InsectCatalogIdentificationTransaction transaction;

    @Test
    void executePersistsSpeciesAndParentRanksAndImageAndObservation() {
        CatalogIdentification id = catalogIdentification();

        transaction.execute(id);

        // Parent ranks created
        assertThat(query.orders().getByName(ORDER_NAME)).isPresent();
        assertThat(query.families().getByName(FAMILY_NAME)).isPresent();
        assertThat(query.genera().getByName(GENUS_NAME)).isPresent();

        // Species created
        assertThat(query.species().getByName(SPECIES_NAME)).isPresent();

        // A new order has no catalogue parent, so it is placed at the Insecta floor, and each new rank
        // below it takes its parent's placement
        assertThat(query.orders().getByName(ORDER_NAME).get().placedIn()).isEqualTo(INSECTA);
        assertThat(query.families().getByName(FAMILY_NAME).get().placedIn()).isEqualTo(INSECTA);
        assertThat(query.genera().getByName(GENUS_NAME).get().placedIn()).isEqualTo(INSECTA);
        assertThat(query.species().getByName(SPECIES_NAME).get().placedIn()).isEqualTo(INSECTA);

        // Image persisted
        InsectEntityCollections.ImageCollection images = query.images().forParentName(SPECIES_NAME);
        assertThat(images.stream().toList()).hasSize(1);
        assertThat(images.stream().toList().getFirst().resourceName())
                .isEqualTo(FileName.of("IMG_0001.jpg"));

        // Observation persisted
        assertThat(query.observations().getByName(OBSERVATION_ID)).isPresent();
        assertThat(query.observations().getByName(OBSERVATION_ID).get().observedBy())
                .isEqualTo(NaturalistName.of("pat"));
    }

    @Test
    void executeIsIdempotentForExistingSpecies() {
        CatalogIdentification first = catalogIdentification();
        transaction.execute(first);

        // Second identification of the same species — different image and observation
        InsectObservationId secondObsId = InsectObservationId.create();
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> secondImage = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), SPECIES_NAME, Instant.now(),
                FileName.of("IMG_0002.jpg"), secondObsId);
        OrganismObservation<InsectObservationId, InsectRankName> secondObs = new OrganismObservation<InsectObservationId, InsectRankName>(
                secondObsId, NaturalistName.of("pat"), SPECIES_NAME,
                Instant.now(), "second sighting", null, null, null);
        CatalogIdentification second = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()),
                taxonomy(), secondImage, secondObs,
                List.of(), List.of(), Map.of());

        transaction.execute(second);

        // Species still exists (not duplicated)
        assertThat(query.species().getByName(SPECIES_NAME)).isPresent();

        // Both images persisted
        InsectEntityCollections.ImageCollection images = query.images().forParentName(SPECIES_NAME);
        assertThat(images.stream().toList()).hasSize(2);

        // Both observations persisted
        assertThat(query.observations().getByName(OBSERVATION_ID)).isPresent();
        assertThat(query.observations().getByName(secondObsId)).isPresent();
    }

    @Test
    void executeSkipsExistingParentRanks() {
        // First execution creates all parent ranks
        transaction.execute(catalogIdentification());

        // Second species in same genus — parent ranks already exist
        InsectSpeciesName secondSpeciesName = InsectSpeciesName.of("fabricatus-secundus");
        InsectObservationId secondObsId = InsectObservationId.create();
        InsectSpeciesInfo secondSpecies = new InsectSpeciesInfo(
                secondSpeciesName, GENUS_NAME,
                TaxonomicSpecies.of("secundus"),
                description(),
                Set.of(CommonName.of("Second Test Fly")),
                null, null, null, null, null, null, null, null, null);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> secondImage = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), secondSpeciesName, Instant.now(),
                FileName.of("IMG_0003.jpg"), secondObsId);
        OrganismObservation<InsectObservationId, InsectRankName> secondObs = new OrganismObservation<InsectObservationId, InsectRankName>(
                secondObsId, NaturalistName.of("pat"), secondSpeciesName,
                Instant.now(), null, null, null, null);
        CatalogIdentification second = new CatalogIdentification(
                new IdentifiedRankEntity.Species(secondSpecies),
                taxonomy(), secondImage, secondObs,
                List.of(), List.of(), Map.of());

        transaction.execute(second);

        // Both species exist
        assertThat(query.species().getByName(SPECIES_NAME)).isPresent();
        assertThat(query.species().getByName(secondSpeciesName)).isPresent();

        // Parent ranks still exist (not duplicated — no PrimaryKeyConstraintException)
        assertThat(query.orders().getByName(ORDER_NAME)).isPresent();
        assertThat(query.families().getByName(FAMILY_NAME)).isPresent();
        assertThat(query.genera().getByName(GENUS_NAME)).isPresent();
    }

    @Test
    void executePersistsFamilyLevelIdentification() {
        InsectFamilyName familyName = InsectFamilyName.of("bogusidae");
        InsectOrderName orderName = InsectOrderName.of("neuroptera"); // real seeded order — FK valid
        InsectObservationId obsId = InsectObservationId.create();
        InsectFamilyInfo family = new InsectFamilyInfo(
                familyName, orderName,
                TaxonomicFamily.of("Bogusidae"), description(),
                Set.of(CommonName.of("Bogus Lacewings")), null);
        TaxonomicClassification taxonomy = new TaxonomicClassification(
                TaxonomicOrder.of("Neuroptera"), TaxonomicFamily.of("Bogusidae"),
                null, null);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), familyName, Instant.now(),
                FileName.of("IMG_0010.jpg"), obsId);
        OrganismObservation<InsectObservationId, InsectRankName> observation = new OrganismObservation<InsectObservationId, InsectRankName>(
                obsId, NaturalistName.of("pat"), familyName,
                Instant.now(), null, null, null, null);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Family(family), taxonomy,
                image, observation, List.of(), List.of(), Map.of());

        transaction.execute(id);

        assertThat(query.orders().getByName(orderName)).isPresent();
        Optional<InsectFamilyInfo> persistedFamily = query.families().getByName(familyName);
        assertThat(persistedFamily).isPresent();
        assertThat(persistedFamily.get().description()).isEqualTo(description());
        // a new family takes its catalogued order's placement
        assertThat(persistedFamily.get().placedIn()).isEqualTo(HOLOMETABOLA);
        assertThat(query.images().forParentName(familyName).stream().toList()).hasSize(1);
        assertThat(query.observations().getByName(obsId)).isPresent();
    }

    @Test
    void executePersistsGenusLevelIdentificationWhoseFamilyIsNew() {
        // The genus carries an upward FK to a family that is not yet catalogued.
        // Resolving parent ranks after inserting the identified entity leaves that
        // FK unresolved at insert time — rejected by the in-memory source's foreign
        // key constraint and, in Postgres, by the genus insert's nested SELECT on
        // insect_family matching no row (zero rows inserted → EntityNotFoundException).
        InsectGenusName genusName = InsectGenusName.of("fictus");
        InsectFamilyName familyName = InsectFamilyName.of("nonexistentidae");
        InsectOrderName orderName = InsectOrderName.of("neuroptera"); // real seeded order
        InsectObservationId obsId = InsectObservationId.create();
        InsectGenusInfo genus = new InsectGenusInfo(
                genusName, familyName, TaxonomicGenus.of("Fictus"), description(),
                Set.of(CommonName.of("Fictitious Lacewings")), null);
        TaxonomicClassification taxonomy = new TaxonomicClassification(
                TaxonomicOrder.of("Neuroptera"), TaxonomicFamily.of("Nonexistentidae"),
                TaxonomicGenus.of("Fictus"), null);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), genusName, Instant.now(),
                FileName.of("IMG_0020.jpg"), obsId);
        OrganismObservation<InsectObservationId, InsectRankName> observation = new OrganismObservation<InsectObservationId, InsectRankName>(
                obsId, NaturalistName.of("pat"), genusName,
                Instant.now(), null, null, null, null);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Genus(genus), taxonomy,
                image, observation, List.of(), List.of(), Map.of());

        transaction.execute(id);

        assertThat(query.orders().getByName(orderName)).isPresent();
        assertThat(query.families().getByName(familyName)).isPresent();
        Optional<InsectGenusInfo> persistedGenus = query.genera().getByName(genusName);
        assertThat(persistedGenus).isPresent();
        // The identified genus keeps its real description — parent resolution
        // never reaches the identified rank, so no PLACEHOLDER can shadow it.
        assertThat(persistedGenus.get().description()).isEqualTo(description());
        // the new family takes the order's placement, and the new genus the family's
        assertThat(query.families().getByName(familyName).get().placedIn()).isEqualTo(HOLOMETABOLA);
        assertThat(persistedGenus.get().placedIn()).isEqualTo(HOLOMETABOLA);
    }

    @Test
    void executeKeepsThePlacementTheIdentifiedRankArrivesWith() {
        InsectFamilyName familyName = InsectFamilyName.of("placedidae");
        InsectObservationId obsId = InsectObservationId.create();
        InsectFamilyInfo family = new InsectFamilyInfo(
                familyName, InsectOrderName.of("neuroptera"),
                TaxonomicFamily.of("Placedidae"), description(), Set.of(), INSECTA);
        TaxonomicClassification taxonomy = new TaxonomicClassification(
                TaxonomicOrder.of("Neuroptera"), TaxonomicFamily.of("Placedidae"), null, null);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), familyName, Instant.now(), FileName.of("IMG_0030.jpg"), obsId);
        OrganismObservation<InsectObservationId, InsectRankName> observation = new OrganismObservation<InsectObservationId, InsectRankName>(
                obsId, NaturalistName.of("pat"), familyName, Instant.now(), null, null, null, null);

        transaction.execute(new CatalogIdentification(
                new IdentifiedRankEntity.Family(family), taxonomy, image, observation, List.of(), List.of(), Map.of()));

        // the order (neuroptera) is placed in holometabola, but the family arrived placed, and that stands
        assertThat(query.families().getByName(familyName).get().placedIn()).isEqualTo(INSECTA);
    }

    @Test
    void executePersistsFeatures() {
        InsectFeatureId featureId = InsectFeatureId.create();
        InsectFeature feature = InsectFeature.of(featureId, "hovering flight");
        OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> assignment =
                OrganismFeatureAssignment.of(
                        InsectFeatureAssignmentId.create(), featureId,
                        SPECIES_NAME, 0);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(),
                image(), observation(),
                List.of(feature), List.of(assignment), Map.of());

        transaction.execute(id);

        OrganismFeatureView<InsectRankName, InsectFeature> featureView = query.features().findByRankName(SPECIES_NAME);
        assertThat(featureView.groups()).hasSize(1);
        assertThat(featureView.groups().getFirst().features()).hasSize(1);
        assertThat(featureView.groups().getFirst().features().getFirst().value())
                .isEqualTo("hovering flight");
    }

    @Test
    void executeUsesPreResolvedDescriptionForNewParentRank() {
        Description resolvedDescription = new Description(
                "Testoptera are imaginary!",
                "Testoptera have no real wings at all.",
                "Order Testoptera demonstrates remarkable fictitious diversity.",
                "Testoptera is a purely synthetic test order.");
        Map<InsectRankName, Description> parentDescriptions = Map.<InsectRankName, Description>of(
                ORDER_NAME, resolvedDescription);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(),
                image(), observation(),
                List.of(), List.of(), parentDescriptions);

        transaction.execute(id);

        Optional<InsectOrderInfo> order = query.orders().getByName(ORDER_NAME);
        assertThat(order).isPresent();
        assertThat(order.get().description().preschool())
                .isEqualTo("Testoptera are imaginary!");
    }

    // ----- fixtures -----

    // Fictitious taxa — must not collide with any seeded catalog data
    private static final InsectSpeciesName SPECIES_NAME = InsectSpeciesName.of("fabricatus-imaginarius");
    private static final InsectGenusName GENUS_NAME = InsectGenusName.of("fabricatus");
    private static final InsectFamilyName FAMILY_NAME = InsectFamilyName.of("fictitiidae");
    private static final InsectOrderName ORDER_NAME = InsectOrderName.of("testoptera");
    private static final InsectObservationId OBSERVATION_ID = InsectObservationId.create();
    private static final CladeName INSECTA = CladeName.of("insecta");
    private static final CladeName HOLOMETABOLA = CladeName.of("holometabola");

    private static CatalogIdentification catalogIdentification() {
        return new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()),
                taxonomy(), image(), observation(),
                List.of(), List.of(), Map.of());
    }

    private static InsectSpeciesInfo species() {
        return new InsectSpeciesInfo(
                SPECIES_NAME, GENUS_NAME,
                TaxonomicSpecies.of("imaginarius"),
                description(),
                Set.of(CommonName.of("Imaginary Test Fly")),
                null, null, null, null, null, null, null, null, null);
    }

    private static TaxonomicClassification taxonomy() {
        return new TaxonomicClassification(
                TaxonomicOrder.of("Testoptera"),
                TaxonomicFamily.of("Fictitiidae"),
                TaxonomicGenus.of("Fabricatus"),
                TaxonomicSpecies.of("imaginarius"));
    }

    private static OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image() {
        return new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), SPECIES_NAME, Instant.now(),
                FileName.of("IMG_0001.jpg"), OBSERVATION_ID);
    }

    private static OrganismObservation<InsectObservationId, InsectRankName> observation() {
        return new OrganismObservation<InsectObservationId, InsectRankName>(
                OBSERVATION_ID, NaturalistName.of("pat"), SPECIES_NAME,
                Instant.now(), null, null, null, null);
    }

    private static Description description() {
        return new Description(
                "A small hover fly that looks like a tiny bee.",
                "Hover flies in the genus Eupeodes are important pollinators and aphid predators.",
                "Eupeodes fumipennis is a Syrphid fly whose larvae are voracious aphid predators.",
                "E. fumipennis is a Palearctic-Nearctic hover fly with larval aphidophagy.");
    }

    /**
     * A transaction the graph hands out is traced: each call the test makes is its own count, so a
     * loop over two identifications reads each parent rank once per call, never twice in one.
     */
    @Test
    void twoCallsFromTheTestAreTwoCounts() {
        InsectCatalogIdentificationTransaction fromGraph = nte.get(InsectCatalogIdentificationTransaction.class);
        InsectSpeciesName secondSpeciesName = InsectSpeciesName.of("fabricatus-tertius");
        InsectObservationId secondObsId = InsectObservationId.create();
        InsectSpeciesInfo secondSpecies = new InsectSpeciesInfo(
                secondSpeciesName, GENUS_NAME,
                TaxonomicSpecies.of("tertius"),
                description(),
                Set.of(CommonName.of("Third Test Fly")),
                null, null, null, null, null, null, null, null, null);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> secondImage = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), secondSpeciesName, Instant.now(),
                FileName.of("IMG_0030.jpg"), secondObsId);
        OrganismObservation<InsectObservationId, InsectRankName> secondObs = new OrganismObservation<InsectObservationId, InsectRankName>(
                secondObsId, NaturalistName.of("pat"), secondSpeciesName,
                Instant.now(), null, null, null, null);
        CatalogIdentification second = new CatalogIdentification(
                new IdentifiedRankEntity.Species(secondSpecies),
                taxonomy(), secondImage, secondObs,
                List.of(), List.of(), Map.of());

        for (CatalogIdentification identification : List.of(catalogIdentification(), second)) {
            fromGraph.execute(identification);
        }

        assertThat(query.species().getByName(secondSpeciesName)).isPresent();
        assertThat(query.images().forParentName(secondSpeciesName).stream().toList()).hasSize(1);
        assertThat(query.observations().getByName(secondObsId)).isPresent();
    }
}
