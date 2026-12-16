package com.naturalist.console.ecology;

import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.PhotoReviewCommand;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.insects.InsectImageId;
import com.naturalist.insects.InsectObservationId;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.Visibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Approving the fixture's submitted journal photo (Patrick's pipevine swallowtail laying eggs) through the wired app:
 * the real insects receiver records it, and the species page shows the same stored photo. {@link DirtiesContext}: the
 * approval writes to the shared in-memory database.
 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PhotoReviewApprovalTest {

    private static final SightingPhotoId SUBMITTED = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;
    private static final InsectRankName SWALLOWTAIL = InsectSpeciesName.of("battus-philenor");

    @Autowired
    WebApplicationContext context;
    @Autowired
    PhotoReviewCommand reviews;
    @Autowired
    JournalQuery journal;
    @Autowired
    InsectQuery insects;
    @Autowired
    PhotoQuery photos;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void approve_publishesAndListsOnTheRankPage() throws Exception {
        SightingPhoto submitted = journal.photos().getByName(SUBMITTED).orElseThrow();

        reviews.approve(SUBMITTED);

        assertThat(photos.byId(submitted.photo())).get().extracting(Photo::visibility).isEqualTo(Visibility.PUBLIC);
        assertThat(insects.images().forParentName(SWALLOWTAIL).stream().map(OrganismImage::photo))
                .contains(submitted.photo());
        mockMvc.perform(get("/insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/photos/" + NamedValues.value(submitted.photo()))));
    }

    @Test
    void approve_sharedObservation_carriesNoPlace() {
        SightingPhoto submitted = journal.photos().getByName(SUBMITTED).orElseThrow();
        Sighting sighting = journal.sightings().getByName(submitted.sightingId()).orElseThrow();
        assertThat(sighting.zone()).as("the fixture sighting has a place and notes to leave behind").isNotNull();
        assertThat(sighting.notes()).isNotNull();

        reviews.approve(SUBMITTED);

        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = insects.images()
                .forParentName(SWALLOWTAIL).stream()
                .filter(each -> each.photo().equals(submitted.photo()))
                .findFirst().orElseThrow();
        OrganismObservation<InsectObservationId, InsectRankName> observation = insects.observations()
                .getByName(image.observationId()).orElseThrow();
        assertThat(observation.observedBy()).isEqualTo(sighting.observedBy());
        assertThat(observation.observedOn()).isEqualTo(sighting.observedOn());
        assertThat(observation.subject()).isEqualTo(SWALLOWTAIL);
        assertThat(observation.location()).isNull();
        assertThat(observation.area()).isNull();
        assertThat(observation.notes()).isNull();
        assertThat(observation.identification()).isNull();
    }
}
