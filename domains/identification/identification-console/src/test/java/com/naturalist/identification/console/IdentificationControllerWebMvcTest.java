package com.naturalist.identification.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.journal.TooManyPendingIdentificationsException;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.BulkheadFullException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import static com.naturalist.identification.console.IdentificationControllerTestConfig.SIGHTINGS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The shared {@code /identify} page: the form with its target words and examples, a submit the journal takes (to the
 * journal with the submitted notice) or refuses (three already waiting), and the edge's own refusals, which stop
 * before the journal is called so nothing is stored.
 */
@WebMvcTest
class IdentificationControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = IdentificationControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final String TARGET = "the orange butterfly";

    @Autowired
    MockMvc mockMvc;

    @BeforeEach
    void resetCommand() {
        SIGHTINGS.reset();
    }

    @Test
    void get_identify_showsTargetFieldAndExamples() throws Exception {
        mockMvc.perform(get("/identify"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/identify\"")))
                .andExpect(content().string(containsString("What should we identify?")))
                .andExpect(content().string(containsString("name=\"target\"")))
                .andExpect(content().string(containsString("maxlength=\"200\"")))
                .andExpect(content().string(containsString("Photos that work")))
                .andExpect(content().string(containsString("/identification/examples/works-skipper.jpg")))
                .andExpect(content().string(containsString("/identification/examples/works-carpenter-bee.jpg")))
                .andExpect(content().string(containsString("/identification/examples/works-painted-lady.jpg")))
                .andExpect(content().string(containsString("Better kept as a picture of a place")))
                .andExpect(content().string(containsString("/identification/examples/place-garden-bed.jpg")));
    }

    @Test
    void exampleImages_areOnTheClasspath() {
        for (String name : List.of("works-skipper", "works-carpenter-bee", "works-painted-lady", "place-garden-bed")) {
            assertThat(getClass().getResource("/static/identification/examples/" + name + ".jpg"))
                    .as(name).isNotNull();
        }
    }

    @Test
    void identify_submitted_redirectsToTheJournalWithTheNotice() throws Exception {
        SIGHTINGS.answers(PendingIdentificationId.create());

        mockMvc.perform(identify().param("target", "  " + TARGET + " ").param("notes", "on the lavender")
                .param("capturedAt", "2026-07-04T15:30:00Z")
                .param("location", "backyard, Redding CA")
                .param("areaLat", "1092").param("areaLon", "-2945"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attribute(IdentificationController.SUBMITTED_ATTRIBUTE, true));

        assertThat(SIGHTINGS.calls).singleElement().satisfies(call -> {
            assertThat(call.naturalist()).isEqualTo(NaturalistName.of("pat-way"));
            assertThat(call.searched()).as("the photo's organism is the only participant").isEmpty();
            assertThat(call.interactions()).isEmpty();
            assertThat(call.observedOn()).as("the photo's capture time").isEqualTo(
                    Instant.parse("2026-07-04T15:30:00Z"));
            assertThat(call.zone()).isNull();
            assertThat(call.subZone()).isNull();
            assertThat(call.notes()).isEqualTo("on the lavender");
            assertThat(call.row().target()).as("the words as typed; the journal trims").isEqualTo(
                    "  " + TARGET + " ");
            assertThat(call.row().count()).isNull();
            assertThat(call.row().stage()).isNull();
            assertThat(call.row().photo().bytes()).isEqualTo(ImageFixtures.decodableJpeg());
            assertThat(call.row().location()).as("context for the model").isEqualTo("backyard, Redding CA");
            assertThat(call.row().area()).as("context for the model").isEqualTo(GridCell.of(1092, -2945));
        });
    }

    @Test
    void identify_submitted_sightingCarriesGridArea() throws Exception {
        SIGHTINGS.answers(PendingIdentificationId.create());

        mockMvc.perform(identify().param("target", TARGET).param("location", "backyard, Redding CA")
                .param("areaLat", "1092").param("areaLon", "-2945"))
                .andExpect(status().is3xxRedirection());

        assertThat(SIGHTINGS.calls).singleElement().satisfies(call ->
                assertThat(call.area()).as("the typed cell is the sighting's own area")
                        .isEqualTo(GridCell.of(1092, -2945)));
    }

    @Test
    void identify_submitted_noTypedArea_sightingCarriesTheCellFromThePhotosLocation() throws Exception {
        SIGHTINGS.answers(PendingIdentificationId.create());
        byte[] located = ImageFixtures.decodableJpeg(ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, null, 40.58, -122.39));
        GridCell fromPhoto = GridCell.resolve(null, ImageUpload.of(located));

        mockMvc.perform(multipart("/identify").file(photo(located)).param("target", TARGET)
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().is3xxRedirection());

        assertThat(fromPhoto).isNotNull();
        assertThat(SIGHTINGS.calls).singleElement().satisfies(call -> {
            assertThat(call.area()).isEqualTo(fromPhoto);
            assertThat(call.row().area()).as("the hint is only what was typed").isNull();
        });
    }

    @Test
    void identify_submitted_storesNothingItself() throws Exception {
        long before = storedFiles();
        SIGHTINGS.answers(PendingIdentificationId.create());

        String landed = mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(landed).as("the naturalist lands on their own journal, never a rank page")
                .isEqualTo("/journal");
        assertThat(storedFiles()).as("the page stores nothing itself: the photo goes to the journal").isEqualTo(before);
    }

    @Test
    void identify_submitted_withoutCaptureTime_isObservedNow() throws Exception {
        SIGHTINGS.answers(PendingIdentificationId.create());
        Instant before = Instant.now();

        mockMvc.perform(identify().param("target", TARGET).param("capturedAt", "last tuesday"))
                .andExpect(status().is3xxRedirection());

        assertThat(SIGHTINGS.calls).singleElement().satisfies(call ->
                assertThat(call.observedOn()).as("an unreadable date is carried on without")
                        .isBetween(before, Instant.now()));
        assertThat(database.counts().violations("IdentificationController.identify.capturedAt")).hasSize(1);
    }

    @Test
    void identify_submitted_withoutLocationOrArea_handsTheJournalNull() throws Exception {
        SIGHTINGS.answers(PendingIdentificationId.create());

        mockMvc.perform(identify().param("target", TARGET).param("location", "  "))
                .andExpect(status().is3xxRedirection());

        assertThat(SIGHTINGS.calls).singleElement().satisfies(call -> {
            assertThat(call.row().location()).isNull();
            assertThat(call.row().area()).isNull();
            assertThat(call.area()).isNull();
        });
    }

    @Test
    void identify_submitted_flashesOnlyTheNotice() throws Exception {
        SIGHTINGS.answers(PendingIdentificationId.create());

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeCount(1))
                .andExpect(flash().attribute(IdentificationController.SUBMITTED_ATTRIBUTE, true));
    }

    @Test
    void identify_storeBusyOrTimedOut_redirectsWithLimitBusy() throws Exception {
        for (RuntimeException busy : List.of(new BulkheadFullException("Bulkhead 'image.store.write' is full"),
                new IllegalStateException("Timeout 'image.store.write' exceeded its configured duration",
                        new TimeoutException()))) {
            SIGHTINGS.throwing(busy);

            mockMvc.perform(identify().param("target", TARGET))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/identify?limit=BUSY"));
        }

        assertThat(database.counts().violations("IdentificationController.identify.notBusy")).hasSize(2)
                .allSatisfy(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void identify_threeWaiting_redirectsWithLimitWaiting() throws Exception {
        SIGHTINGS.throwing(new TooManyPendingIdentificationsException("journal", Set.of()));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=WAITING"));
    }

    @Test
    void post_unreadableCell_redirectsWithAreaError_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("areaLat", "0").param("areaLon", "4320"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=area"));

        assertThat(SIGHTINGS.calls).isEmpty();
        assertThat(database.counts().violationsUnder("IdentificationController.identify.area")).hasSize(1);
    }

    @Test
    void post_notesOverMaxLength_redirectsWithNotesError_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("notes", "x".repeat(Sighting.MAX_NOTES_LENGTH + 1)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=notes"));

        assertThat(SIGHTINGS.calls).isEmpty();
        assertThat(database.counts().violations("IdentificationController.identify.notes")).hasSize(1);
    }

    @Test
    void post_signedOut_redirectsToTheForm_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(multipart("/identify").file(photo(ImageFixtures.decodableJpeg())).param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify"));

        assertThat(SIGHTINGS.calls).isEmpty();
    }

    @Test
    void identify_blankTarget_formErrorNoSpend() throws Exception {
        mockMvc.perform(identify().param("target", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(SIGHTINGS.calls).as("the command is never called, so nothing is spent").isEmpty();
        assertThat(database.counts().violations("IdentificationController.identify.target")).hasSize(1);
    }

    @Test
    void identify_missingTarget_formErrorNoSpend() throws Exception {
        mockMvc.perform(identify())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(SIGHTINGS.calls).isEmpty();
    }

    @Test
    void identify_targetOver200_formError() throws Exception {
        mockMvc.perform(identify().param("target", "a".repeat(201)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(SIGHTINGS.calls).isEmpty();
    }

    @Test
    void identify_target200AfterTrimming_isTaken() throws Exception {
        SIGHTINGS.answers(PendingIdentificationId.create());

        mockMvc.perform(identify().param("target", "  " + "a".repeat(200) + "  "))
                .andExpect(status().is3xxRedirection());

        assertThat(SIGHTINGS.calls).hasSize(1);
    }

    @Test
    void get_identify_targetError_rendersTheTargetCopy() throws Exception {
        mockMvc.perform(get("/identify").param("error", "target"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Say what to identify, in at most 200 characters; nothing was identified.")));
    }

    @Test
    void get_identify_unknownLimitAndError_renderNoMessage_andAreCounted() throws Exception {
        mockMvc.perform(get("/identify").param("limit", "FOREVER").param("error", "sky"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("role=\"alert\""))))
                .andExpect(content().string(not(containsString("class=\"error\""))));

        assertThat(database.counts().violations("IdentificationController.identifyForm.limit")).hasSize(1);
        assertThat(database.counts().violations("IdentificationController.identifyForm.error")).hasSize(1);
    }

    @Test
    void get_identify_staleBudgetLimits_renderNoMessage_andAreCounted() throws Exception {
        for (String stale : List.of("PER_USER", "DAILY", "MONTHLY", "CREDITS")) {
            mockMvc.perform(get("/identify").param("limit", stale))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("role=\"alert\""))));
        }

        assertThat(database.counts().violations("IdentificationController.identifyForm.limit")).hasSize(4);
    }

    // -- the moved image-refused, over-budget, rate-limited and busy cases

    @Test
    void identify_answers422_whenTheFormatIsUnsupported() throws Exception {
        assertImageRefused(new MockMultipartFile("image", "photo.heic", "image/heic",
                "not a photo this site takes".getBytes(StandardCharsets.UTF_8)));
        assertThat(SIGHTINGS.calls).as("nothing is spent").isEmpty();
    }

    @Test
    void identify_answers422_whenThePhotoIsUnstorable() throws Exception {
        assertImageRefused(new MockMultipartFile("image", "bomb.png", "image/png", pixelBomb()));
        assertThat(SIGHTINGS.calls).as("nothing is spent").isEmpty();
    }

    @Test
    void identify_answers422_whenTheStoreRefusesThePhotoBody() throws Exception {
        SIGHTINGS.throwing(new ImageRefusedException("ImageStore.store", Set.of()));

        assertImageRefused(photo(ImageFixtures.corruptBodyPng()));
    }

    @Test
    void identify_pipelineInvariantViolation_isNotMappedToImageError() {
        SIGHTINGS.throwing(new InvariantViolationException("vision.pipeline", Set.of()));

        assertThatThrownBy(() -> mockMvc.perform(identify().param("target", TARGET)))
                .hasRootCauseInstanceOf(InvariantViolationException.class);
    }

    @Test
    void get_identify_rendersEachLimitCopy() throws Exception {
        Map<String, String> copy = Map.of(
                "RATE", "Too many identification requests right now.",
                "WAITING", "You have 3 identifications in progress — check back when one finishes.",
                "BUSY", "The photo store is busy. Wait a moment and try again.");
        for (Map.Entry<String, String> entry : copy.entrySet()) {
            mockMvc.perform(get("/identify").param("limit", entry.getKey()))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(entry.getValue())));
        }
    }

    private void assertImageRefused(MockMultipartFile image) throws Exception {
        long before = storedFiles();

        mockMvc.perform(multipart("/identify").file(image).param("target", TARGET)
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("That file is not a JPEG, PNG or WebP photo under 20 MB.")));

        assertThat(storedFiles()).as("nothing is stored").isEqualTo(before);
    }

    private static MockMultipartHttpServletRequestBuilder identify() {
        return (MockMultipartHttpServletRequestBuilder) multipart("/identify")
                .file(photo(ImageFixtures.decodableJpeg()))
                .requestAttr(CURRENT_NATURALIST, "pat-way");
    }

    private static MockMultipartFile photo(byte[] bytes) {
        return new MockMultipartFile("image", "photo.jpg", "image/jpeg", bytes);
    }

    /** A well-formed PNG whose header declares 50000 x 50000 pixels: a valid upload the store cannot use. */
    private static byte[] pixelBomb() {
        byte[] header = ByteBuffer.allocate(13).putInt(50_000).putInt(50_000).put((byte) 8).put((byte) 2)
                .put((byte) 0).put((byte) 0).put((byte) 0).array();
        return ImageFixtures.png(ImageFixtures.chunk("IHDR", header), ImageFixtures.idat(), ImageFixtures.iend());
    }

    private static long storedFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(IdentificationControllerTestConfig.IMAGE_ROOT)) {
            return walk.filter(Files::isRegularFile).count();
        }
    }
}
