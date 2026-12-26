package com.naturalist.identification;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantSpeciesName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RankPhotoTypesTest {

    private static final Instant SEEN = Instant.parse("2026-05-09T12:00:00Z");

    private record RankPhotoTypesTestDomain() implements DomainId {
        @Override
        public String value() {
            return "arachnids";
        }
    }

    private static boolean isValid(Observable value) {
        return Observer.forClass(RankPhotoTypesTest.class).forMethod("isValid")
                .observable(value, "value").violations().isEmpty();
    }

    @Test
    void mover_neitherAdminNorNaturalist_isInvalid() {
        assertThat(isValid(new RankPhotoMover(false, null))).isFalse();
    }

    @Test
    void sightedAs_withoutADay_isInvalid() {
        assertThat(isValid(new SightedAs(null, null, null))).isFalse();
    }

    @Test
    void sightedAs_locationOverTheLimit_isInvalid() {
        assertThat(isValid(new SightedAs(SEEN, "a".repeat(IdentificationCommand.MAX_LOCATION_LENGTH), null)))
                .isTrue();
        assertThat(isValid(new SightedAs(SEEN, "a".repeat(IdentificationCommand.MAX_LOCATION_LENGTH + 1), null)))
                .isFalse();
    }

    @Test
    void sightedAs_notesOver2000_isInvalid() {
        assertThat(isValid(new SightedAs(SEEN, null, "a".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1))))
                .isFalse();
    }

    @Test
    void sightedAs_noPlaceNoNotes_isValid() {
        assertThat(isValid(new SightedAs(SEEN, null, null))).isTrue();
    }

    @Test
    void foundRankPhoto_ofAPhotoOnAnotherRank_isInvalid() {
        EntityRef pipevine = new EntityRef(new RankPhotoTypesTestDomain(), PlantSpeciesName.of("aristolochia-californica"));
        EntityRef sunflower = new EntityRef(new RankPhotoTypesTestDomain(), PlantSpeciesName.of("helianthus-annuus"));
        RankPhoto photo = new RankPhoto(
                pipevine, PhotoId.of(UUID.fromString("019b2a00-3001-7000-8000-000000003001")), SEEN, null);

        assertThat(isValid(new FoundRankPhoto<>(pipevine, photo, "rows"))).isTrue();
        assertThat(isValid(new FoundRankPhoto<>(pipevine, null, "rows"))).isTrue();
        assertThat(isValid(new FoundRankPhoto<>(sunflower, photo, "rows"))).isFalse();
    }

    @Test
    void pagePlacement_withoutNaturalist_isValid() {
        EolTaxon apis = new EolTaxon(EolTaxonName.fromTaxonId("EOL-000000000001"), null, "Apis", "Apis", null, null,
                EolPageId.of("1"), null, new EolProvenance("dh-3-2", "EOL", null));
        EolPlacement placement = new EolPlacement(apis, EolLineage.of(List.of(apis)), List.of(),
                EolReleaseName.of("dh-3-2"));

        assertThat(isValid(new PagePlacement(placement, null))).isTrue();
    }
}
