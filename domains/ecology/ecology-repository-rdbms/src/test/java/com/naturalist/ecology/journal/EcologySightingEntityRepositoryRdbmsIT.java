package com.naturalist.ecology.journal;

import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.PreparedStatement;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The {@link EcologySightingRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded standing DB; each test
 * rolls back.
 */
class EcologySightingEntityRepositoryRdbmsIT implements EcologySightingRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public JournalRepository.SightingRepository repository() {
        ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
        return new EcologySightingEntityRepositoryRdbms(rdbms.mapper(EcologySightingMapper.class),
                new EcologySightingTransaction(rdbms.mapper(EcologySightingMapper.class), codec), codec);
    }

    /** The photos live in Postgres here, so they go through the photo repository, not the in-memory source. */
    @Override
    public void deletePhotos(Set<SightingPhotoId> photos) {
        ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
        EcologySightingPhotoEntityRepositoryRdbms photoRepository = new EcologySightingPhotoEntityRepositoryRdbms(
                rdbms.mapper(EcologySightingPhotoMapper.class),
                new EcologySightingPhotoTransaction(rdbms.mapper(EcologySightingPhotoMapper.class), codec), codec);
        photos.forEach(photoRepository::delete);
    }

    /** The stories live in Postgres here, so they are read through the story repository. */
    @Override
    public List<Story> allStories() {
        return new EcologyStoryEntityRepositoryRdbms(rdbms.mapper(EcologyStoryMapper.class),
                new EcologyStoryTransaction(rdbms.mapper(EcologyStoryMapper.class)))
                .getPage(PageRequest.first(100)).content();
    }

    /**
     * A stored interaction whose kind no longer names an {@link InteractionKind} is skipped (and counted at WARN), not
     * folded and not thrown on: planted in the swallowtail-only Box 1 sighting, it would otherwise add a third sighting
     * to the honey bee and borage pair.
     */
    @Test
    void summaryOfZone_storedRowWithAnUnknownKind_isSkipped() throws Exception {
        try (PreparedStatement plant = rdbms.connection().prepareStatement("""
                     INSERT INTO sighting_interaction (sighting_id, ordinal, subject_domain, subject_rank, subject_name, kind,
                         object_domain, object_rank, object_name)
                     SELECT ?::uuid, 99, subject_domain, subject_rank, subject_name, 'NOT_A_KIND',
                         object_domain, object_rank, object_name
                     FROM sighting_interaction WHERE sighting_id = ?::uuid AND ordinal = 0
                     """)) {
            plant.setString(1, NamedValues.value(TestEcologyIdentifiers.Sightings.BoxSwallowtail.id).toString());
            plant.setString(2, NamedValues.value(TestEcologyIdentifiers.Sightings.BoxNectar.id).toString());
            assertThat(plant.executeUpdate()).isEqualTo(1);
        }

        ZoneSightings summary = repository().summaryOfZone(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id);

        assertThat(summary.pairs()).containsExactly(new PairSeen(
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE,
                Map.of(InteractionKind.NECTAR_FROM, 1, InteractionKind.VISITS, 1, InteractionKind.POLLEN_FROM, 1),
                2));
    }
}
