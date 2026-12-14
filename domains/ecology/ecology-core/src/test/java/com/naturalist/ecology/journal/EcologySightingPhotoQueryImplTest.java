package com.naturalist.ecology.journal;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.JournalEntityCollections.SightingPhotoCollection;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologySightingPhotoQueryImplTest
        implements EntityQueryContractTest<SightingPhotoId, SightingPhoto, SightingPhotoCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    JournalQuery journalQuery;

    @Override
    public EntityQuery<SightingPhotoId, SightingPhoto, SightingPhotoCollection> query() {
        return journalQuery.photos();
    }

    @Override
    public SightingPhotoId notFoundName() {
        return TestEcologyIdentifiers.NotFound.photo;
    }

    @Override
    public List<SightingPhotoId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id,
                TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id);
    }

    @Test
    void forSightings_nullSightings_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.photos().forSightings(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("sightings");
    }

    @Test
    void forSightings_returnsThePhotosOfEverySightingInOneRead() {
        SightingPhotoCollection result = journalQuery.photos().forSightings(Set.of(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id,
                TestEcologyIdentifiers.Sightings.EggLaying.id,
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id));

        assertThat(result.size()).isEqualTo(4);
    }
}
