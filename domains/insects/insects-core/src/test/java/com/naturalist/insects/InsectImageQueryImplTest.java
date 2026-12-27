package com.naturalist.insects;

import java.lang.reflect.Proxy;
import com.naturalist.observation.OrganismImage;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectEntityCollections.ImageCollection;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectImageQueryImplTest
        implements EntityQueryContractTest<InsectImageId, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>, ImageCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery.ImageQuery query;

    @Override
    public EntityQuery<InsectImageId, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>, ImageCollection> query() {
        return query;
    }

    @Override
    public InsectImageId notFoundName() {
        return TestInsectsIdentifiers.InsectSpecies.NotFound.imageId;
    }

    @Override
    public List<InsectImageId> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9047.id,
                TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9048.id);
    }

    @Test
    void forParentName_returnsAllImagesForThatGenus() {
        ImageCollection collection =
                query.forParentName(TestInsectsIdentifiers.InsectGenus.Empoasca.name);

        assertThat(collection.size()).isGreaterThanOrEqualTo(2);
        assertThat(collection.stream())
                .allMatch(image -> image.parentName()
                        .equals(TestInsectsIdentifiers.InsectGenus.Empoasca.name));
        assertThat(collection.stream().map(OrganismImage::id))
                .contains(
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9047.id,
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9048.id);
    }

    @Test
    void forParentName_speciesWithNoImages_returnsEmpty() {
        ImageCollection collection =
                query.forParentName(TestInsectsIdentifiers.InsectSpecies.HippodamiaConvergens.name);

        assertThat(collection).isNotNull();
        assertThat(collection.isEmpty()).isTrue();
    }

    @Test
    void forParentName_unknownSpecies_returnsEmpty() {
        ImageCollection collection =
                query.forParentName(TestInsectsIdentifiers.InsectSpecies.NotFound.name);

        assertThat(collection.isEmpty()).isTrue();
    }

    @Test
    void forParentName_rejectsNull() {
        assertThatThrownBy(() -> query.forParentName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("parentName");
    }

    @Test
    void forParentName_acceptsSpeciesName() {
        ImageCollection collection =
                query.forParentName(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        assertThat(collection.size()).isGreaterThanOrEqualTo(1);
        assertThat(collection.stream())
                .allMatch(image -> image.parentName()
                        .equals(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name));
    }

    @Test
    void forParentName_acceptsFamilyName() {
        ImageCollection collection =
                query.forParentName(TestInsectsIdentifiers.InsectFamily.Cicadellidae.name);

        assertThat(collection).isNotNull();
        assertThat(collection.isEmpty()).isTrue();
    }

    @Test
    void forParentNames_rejectsNull() {
        assertThatThrownBy(() -> query.forParentNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("parentNames");
    }

    @Test
    void forParentNames_returnsImagesAcrossTheGivenParents() {
        ImageCollection collection = query.forParentNames(Set.of(
                TestInsectsIdentifiers.InsectGenus.Empoasca.name,
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name));

        assertThat(collection.stream().map(OrganismImage::id))
                .contains(
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9047.id,
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9048.id);
        assertThat(collection.stream())
                .allSatisfy(image -> assertThat(image.parentName()).isIn(
                        TestInsectsIdentifiers.InsectGenus.Empoasca.name,
                        TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name));
    }

    /** A stored genus that is not valid is left out with its photographs; the rest of the family still shows. */
    @Test
    void forRankHierarchy_anInvalidStoredRank_isCountedAndLeftOut() {
        InsectGenusName empoasca = TestInsectsIdentifiers.InsectGenus.Empoasca.name;
        InsectGenusInfo stored = nte.get(InsectQuery.class).genera().getByName(empoasca).orElseThrow();
        assertThat(query.forRankHierarchy(stored.familyName()).stream())
                .anyMatch(image -> image.parentName().equals(empoasca));
        InsectQuery.GenusQuery invalidGenus = (InsectQuery.GenusQuery) Proxy.newProxyInstance(
                InsectQuery.GenusQuery.class.getClassLoader(), new Class<?>[]{InsectQuery.GenusQuery.class},
                (proxy, method, args) -> InsectEntityCollections.GenusCollection.of(List.of(stored.withDescription(null))));

        ImageCollection found = new InsectImageQueryImpl(nte.get(InsectRepository.ImageRepository.class),
                nte.get(InsectQuery.SpeciesQuery.class), invalidGenus, nte.get(InsectQuery.FamilyQuery.class))
                .forRankHierarchy(stored.familyName());

        assertThat(found.stream()).noneMatch(image -> image.parentName().equals(empoasca));
        assertThat(nte.counts().violationsUnder("InsectImageQueryImpl.forRankHierarchy.genus")).isNotEmpty();
    }
}
