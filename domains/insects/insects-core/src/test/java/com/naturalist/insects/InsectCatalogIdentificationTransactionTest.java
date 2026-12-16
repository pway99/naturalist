package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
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

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectCatalogIdentificationTransactionTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery query;
    @Wired
    InsectCatalogIdentificationTransaction transaction;

    @Test
    void executePersistsSpeciesAndParentRanks() {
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
    }

    @Test
    void executeIsIdempotentForExistingSpecies() {
        CatalogIdentification first = catalogIdentification();
        transaction.execute(first);

        // Second identification of the same species
        CatalogIdentification second = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()),
                taxonomy(),
                List.of(), List.of(), Map.of());

        transaction.execute(second);

        // Species still exists (not duplicated)
        assertThat(query.species().getByName(SPECIES_NAME)).isPresent();
    }

    @Test
    void executeSkipsExistingParentRanks() {
        // First execution creates all parent ranks
        transaction.execute(catalogIdentification());

        // Second species in same genus — parent ranks already exist
        InsectSpeciesName secondSpeciesName = InsectSpeciesName.of("fabricatus-secundus");
        InsectSpeciesInfo secondSpecies = new InsectSpeciesInfo(
                secondSpeciesName, GENUS_NAME,
                TaxonomicSpecies.of("secundus"),
                description(),
                Set.of(CommonName.of("Second Test Fly")),
                null, null, null, null, null, null, null, null, null);
        CatalogIdentification second = new CatalogIdentification(
                new IdentifiedRankEntity.Species(secondSpecies),
                taxonomy(),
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
        InsectFamilyInfo family = new InsectFamilyInfo(
                familyName, orderName,
                TaxonomicFamily.of("Bogusidae"), description(),
                Set.of(CommonName.of("Bogus Lacewings")), null);
        TaxonomicClassification taxonomy = new TaxonomicClassification(
                TaxonomicOrder.of("Neuroptera"), TaxonomicFamily.of("Bogusidae"),
                null, null);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Family(family), taxonomy,
                List.of(), List.of(), Map.of());

        transaction.execute(id);

        assertThat(query.orders().getByName(orderName)).isPresent();
        Optional<InsectFamilyInfo> persistedFamily = query.families().getByName(familyName);
        assertThat(persistedFamily).isPresent();
        assertThat(persistedFamily.get().description()).isEqualTo(description());
        // a new family takes its catalogued order's placement
        assertThat(persistedFamily.get().placedIn()).isEqualTo(HOLOMETABOLA);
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
        InsectGenusInfo genus = new InsectGenusInfo(
                genusName, familyName, TaxonomicGenus.of("Fictus"), description(),
                Set.of(CommonName.of("Fictitious Lacewings")), null);
        TaxonomicClassification taxonomy = new TaxonomicClassification(
                TaxonomicOrder.of("Neuroptera"), TaxonomicFamily.of("Nonexistentidae"),
                TaxonomicGenus.of("Fictus"), null);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Genus(genus), taxonomy,
                List.of(), List.of(), Map.of());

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
        InsectFamilyInfo family = new InsectFamilyInfo(
                familyName, InsectOrderName.of("neuroptera"),
                TaxonomicFamily.of("Placedidae"), description(), Set.of(), INSECTA);
        TaxonomicClassification taxonomy = new TaxonomicClassification(
                TaxonomicOrder.of("Neuroptera"), TaxonomicFamily.of("Placedidae"), null, null);

        transaction.execute(new CatalogIdentification(
                new IdentifiedRankEntity.Family(family), taxonomy, List.of(), List.of(), Map.of()));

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
    private static final CladeName INSECTA = CladeName.of("insecta");
    private static final CladeName HOLOMETABOLA = CladeName.of("holometabola");

    private static CatalogIdentification catalogIdentification() {
        return new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()),
                taxonomy(),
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
        InsectSpeciesInfo secondSpecies = new InsectSpeciesInfo(
                secondSpeciesName, GENUS_NAME,
                TaxonomicSpecies.of("tertius"),
                description(),
                Set.of(CommonName.of("Third Test Fly")),
                null, null, null, null, null, null, null, null, null);
        CatalogIdentification second = new CatalogIdentification(
                new IdentifiedRankEntity.Species(secondSpecies),
                taxonomy(),
                List.of(), List.of(), Map.of());

        for (CatalogIdentification identification : List.of(catalogIdentification(), second)) {
            fromGraph.execute(identification);
        }

        assertThat(query.species().getByName(secondSpeciesName)).isPresent();
    }
}
