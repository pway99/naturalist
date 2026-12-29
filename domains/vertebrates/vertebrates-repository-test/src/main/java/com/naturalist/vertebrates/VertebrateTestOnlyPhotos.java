package com.naturalist.vertebrates;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.util.List;

/**
 * The two sightings and two photos the storage contracts read. The seed files hold none, since a sighting is a
 * naturalist's own and must not be invented, so each test inserts these; they are never committed anywhere.
 */
final class VertebrateTestOnlyPhotos {

    private VertebrateTestOnlyPhotos() {
    }

    static List<OrganismObservation<VertebrateObservationId, VertebrateRankName>> observations() {
        return List.of(
                observation(TestVertebratesIdentifiers.TestOnly.observation,
                        TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name),
                observation(TestVertebratesIdentifiers.TestOnly.secondObservation,
                        TestVertebratesIdentifiers.VertebrateOrders.Squamata.name));
    }

    static List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> images() {
        return List.of(
                image(TestVertebratesIdentifiers.TestOnly.image,
                        TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name),
                image(TestVertebratesIdentifiers.TestOnly.secondImage,
                        TestVertebratesIdentifiers.VertebrateOrders.Squamata.name));
    }

    private static OrganismObservation<VertebrateObservationId, VertebrateRankName> observation(VertebrateObservationId id, VertebrateRankName subject) {
        return new OrganismObservation<>(id, NaturalistName.of("test-observer"), subject,
                Instant.parse("2026-07-01T00:00:00Z"), "test-only", null, null, null);
    }

    private static OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image(VertebrateImageId id, VertebrateRankName subject) {
        return new OrganismImage<>(id, subject, Instant.parse("2026-07-01T00:00:00Z"), PhotoId.create(), null);
    }
}
