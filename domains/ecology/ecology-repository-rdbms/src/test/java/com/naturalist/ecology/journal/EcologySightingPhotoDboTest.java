package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EcologySightingPhotoDboTest {

    private static final ParticipantRefCodec CODEC = new EcologyParticipantRefCodecMock();

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static SightingPhoto photo(PhotoShare share) {
        return new SightingPhoto(SightingPhotoId.create(), SightingId.create(), Instant.parse("2026-04-04T18:20:00Z"),
                PhotoId.create(), List.of(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL), share);
    }

    @Test
    void aReturnedShareRoundTripsAndCountsNothing() {
        SightingPhoto photo = photo(new PhotoShare(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, ShareStatus.RETURNED,
                Instant.parse("2026-04-05T09:00:00Z"), Instant.parse("2026-04-06T09:00:00Z"), "Out of focus."));

        SightingPhoto read = EcologySightingPhotoDbo.from(photo, CODEC).toEntity(photo.shows(), CODEC);

        assertThat(read).isEqualTo(photo);
        assertThat(counts.violationsUnder("EcologySightingPhotoDbo")).isEmpty();
    }

    @Test
    void aPrivatePhotoRoundTripsWithEveryShareColumnNull() {
        SightingPhoto photo = photo(null);

        EcologySightingPhotoDbo row = EcologySightingPhotoDbo.from(photo, CODEC);

        assertThat(row.toEntity(photo.shows(), CODEC)).isEqualTo(photo);
        assertThat(List.of(String.valueOf(row.shareSubjectDomain), String.valueOf(row.shareSubjectRank),
                String.valueOf(row.shareSubjectName), String.valueOf(row.shareSubmittedOn),
                String.valueOf(row.shareReviewedOn), String.valueOf(row.shareNote))).containsOnly("null");
        assertThat(counts.violationsUnder("EcologySightingPhotoDbo")).isEmpty();
    }

    @Test
    void aShareColumnSetWithoutAStatusIsCountedAndReadsAsPrivate() {
        EcologySightingPhotoDbo row = EcologySightingPhotoDbo.from(photo(null), CODEC);
        row.shareNote = "left behind";
        row.shareSubmittedOn = Instant.parse("2026-04-05T09:00:00Z");

        SightingPhoto read = row.toEntity(List.of(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL), CODEC);

        assertThat(read.share()).isNull();
        assertThat(counts.violations("EcologySightingPhotoDbo.toEntity.row.shareColumnsNullWhenPrivate")).hasSize(1);
    }

    @Test
    void missingSubjectsAreCountedAndReadAsEmpty() {
        SightingPhoto read = EcologySightingPhotoDbo.from(photo(null), CODEC).toEntity(null, CODEC);

        assertThat(read.shows()).isEmpty();
        assertThat(counts.violations("EcologySightingPhotoDbo.toEntity.shows")).hasSize(1);
    }
}
