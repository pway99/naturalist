package com.naturalist.identification.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.PendingIdentification;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;

import static com.naturalist.identification.console.IdentificationControllerTestConfig.ECOLOGY;
import static com.naturalist.identification.console.IdentificationControllerTestConfig.IMAGE_STORE;
import static com.naturalist.identification.console.IdentificationControllerTestConfig.JOURNAL;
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

    /** The signed-in naturalist: {@link #identify} sends the name as the request attribute. */
    private static final NaturalistName PAT = NaturalistName.of("pat-way");

    private static final String TARGET = "the orange butterfly";

    @Autowired
    MockMvc mockMvc;

    @BeforeEach
    void resetCommand() {
        JOURNAL.forget();
        IMAGE_STORE.recover();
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
        mockMvc.perform(identify().param("target", "  " + TARGET + " ").param("notes", "on the lavender")
                .param("capturedAt", "2026-07-04T15:30:00Z")
                .param("location", "backyard, Redding CA")
                .param("areaLat", "1092").param("areaLon", "-2945"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attribute(IdentificationController.SUBMITTED_ATTRIBUTE, true));

        assertThat(requests()).singleElement().satisfies(request -> {
            assertThat(request.naturalist()).isEqualTo(PAT);
            assertThat(request.searched()).as("the photo's organism is the only participant").isEmpty();
            assertThat(request.interactions()).isEmpty();
            assertThat(request.observedOn()).as("the photo's capture time").isEqualTo(
                    Instant.parse("2026-07-04T15:30:00Z"));
            assertThat(request.zone()).isNull();
            assertThat(request.subZone()).isNull();
            assertThat(request.notes()).isEqualTo("on the lavender");
            assertThat(request.target()).as("the journal trims the words").isEqualTo(TARGET);
            assertThat(request.count()).isNull();
            assertThat(request.stage()).isNull();
            assertThat(request.location()).as("context for the model").isEqualTo("backyard, Redding CA");
        });
        assertThat(JOURNAL.identifyRows()).singleElement().satisfies(row -> {
            assertThat(row.target()).as("the words as typed; the journal trims").isEqualTo("  " + TARGET + " ");
            assertThat(row.count()).isNull();
            assertThat(row.stage()).isNull();
            assertThat(row.photo().bytes()).isEqualTo(ImageFixtures.decodableJpeg());
            assertThat(row.location()).as("context for the model").isEqualTo("backyard, Redding CA");
            assertThat(row.area()).as("context for the model").isEqualTo(GridCell.of(1092, -2945));
        });
    }

    @Test
    void identify_submitted_sightingCarriesGridArea() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("location", "backyard, Redding CA")
                .param("areaLat", "1092").param("areaLon", "-2945"))
                .andExpect(status().is3xxRedirection());

        assertThat(requests()).singleElement().satisfies(request ->
                assertThat(request.area()).as("the typed cell is the sighting's own area")
                        .isEqualTo(GridCell.of(1092, -2945)));
    }

    @Test
    void identify_submitted_noTypedArea_sightingCarriesTheCellFromThePhotosLocation() throws Exception {
        byte[] located = ImageFixtures.decodableJpeg(ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, null, 40.58, -122.39));
        GridCell fromPhoto = GridCell.resolve(null, ImageUpload.of(located));

        mockMvc.perform(multipart("/identify").file(photo(located)).param("target", TARGET)
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().is3xxRedirection());

        assertThat(fromPhoto).isNotNull();
        assertThat(requests()).singleElement().satisfies(request ->
                assertThat(request.area()).isEqualTo(fromPhoto));
        assertThat(JOURNAL.identifyRows()).singleElement().satisfies(row ->
                assertThat(row.area()).as("the hint is only what was typed").isNull());
    }

    @Test
    void identify_submitted_storesNothingItself() throws Exception {
        int before = IMAGE_STORE.calls().size();

        String landed = mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(landed).as("the naturalist lands on their own journal, never a rank page")
                .isEqualTo("/journal");
        assertThat(IMAGE_STORE.calls().stream().skip(before).filter(call -> !call.equals("requireStorable")))
                .as("the page stores nothing itself: the journal stores the one photo, where a request's photo waits")
                .containsExactly("store " + JournalSettings.PENDING_PHOTO_SPACE);
    }

    @Test
    void identify_submitted_withoutCaptureTime_isObservedNow() throws Exception {
        Instant before = Instant.now();

        mockMvc.perform(identify().param("target", TARGET).param("capturedAt", "last tuesday"))
                .andExpect(status().is3xxRedirection());

        assertThat(requests()).singleElement().satisfies(request ->
                assertThat(request.observedOn()).as("an unreadable date is carried on without")
                        .isBetween(before, Instant.now()));
        assertThat(database.counts().violations("IdentificationController.identify.capturedAt")).hasSize(1);
    }

    @Test
    void identify_submitted_withoutLocationOrArea_handsTheJournalNull() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("location", "  "))
                .andExpect(status().is3xxRedirection());

        assertThat(JOURNAL.identifyRows()).singleElement().satisfies(row -> {
            assertThat(row.location()).isNull();
            assertThat(row.area()).isNull();
        });
        assertThat(requests()).singleElement().satisfies(request -> {
            assertThat(request.location()).isNull();
            assertThat(request.area()).isNull();
        });
    }

    @Test
    void identify_submitted_flashesOnlyTheNotice() throws Exception {
        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeCount(1))
                .andExpect(flash().attribute(IdentificationController.SUBMITTED_ATTRIBUTE, true));
    }

    @Test
    void identify_storeBusyOrTimedOut_redirectsWithLimitBusy() throws Exception {
        assertBusy(new BulkheadFullException("Bulkhead 'image.store.write' is full"));
        assertBusy(new IllegalStateException("Timeout 'image.store.write' exceeded its configured duration",
                new TimeoutException()));

        assertThat(database.counts().violations("IdentificationController.identify.notBusy")).hasSize(2)
                .allSatisfy(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void identify_threeWaiting_redirectsWithLimitWaiting() throws Exception {
        mockMvc.perform(identify().param("target", TARGET)).andExpect(redirectedUrl("/journal"));
        mockMvc.perform(identify().param("target", TARGET)).andExpect(redirectedUrl("/journal"));
        mockMvc.perform(identify().param("target", TARGET)).andExpect(redirectedUrl("/journal"));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=WAITING"));

        assertThat(requests()).as("the fourth is not kept").hasSize(3);

        assertThat(database.counts().violations("IdentificationController.identify.pendingWithinLimit")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void post_unreadableCell_redirectsWithAreaError_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("areaLat", "0").param("areaLon", "4320"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=area"));

        assertThat(JOURNAL.calls()).isEmpty();
        assertThat(database.counts().violationsUnder("IdentificationController.identify.area")).hasSize(1);
    }

    @Test
    void post_notesOverMaxLength_redirectsWithNotesError_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("notes", "x".repeat(Sighting.MAX_NOTES_LENGTH + 1)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=notes"));

        assertThat(JOURNAL.calls()).isEmpty();
        assertThat(database.counts().violations("IdentificationController.identify.notes")).hasSize(1);
    }

    @Test
    void post_signedOut_redirectsToTheForm_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(multipart("/identify").file(photo(ImageFixtures.decodableJpeg())).param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify"));

        assertThat(JOURNAL.calls()).isEmpty();
    }

    @Test
    void identify_blankTarget_formErrorNoSpend() throws Exception {
        mockMvc.perform(identify().param("target", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(JOURNAL.calls()).as("the command is never called, so nothing is spent").isEmpty();
        assertThat(database.counts().violations("IdentificationController.identify.target")).hasSize(1);
    }

    @Test
    void identify_missingTarget_formErrorNoSpend() throws Exception {
        mockMvc.perform(identify())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(JOURNAL.calls()).isEmpty();
    }

    @Test
    void identify_targetOver200_formError() throws Exception {
        mockMvc.perform(identify().param("target", "a".repeat(201)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(JOURNAL.calls()).isEmpty();
    }

    @Test
    void identify_locationOver200_formError() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("location", "a".repeat(201)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=location"));

        assertThat(JOURNAL.calls()).as("the command is never called, so nothing is spent").isEmpty();
        assertThat(database.counts().violations("IdentificationController.identify.location")).hasSize(1);
        mockMvc.perform(get("/identify").param("error", "location"))
                .andExpect(content().string(containsString(
                        "Say where in at most 200 characters; nothing was identified.")));
    }

    @Test
    void identify_target200AfterTrimming_isTaken() throws Exception {
        mockMvc.perform(identify().param("target", "  " + "a".repeat(200) + "  "))
                .andExpect(status().is3xxRedirection());

        assertThat(requests()).singleElement().satisfies(request ->
                assertThat(request.target()).isEqualTo("a".repeat(200)));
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
        assertThat(JOURNAL.calls()).as("nothing is spent").isEmpty();
    }

    @Test
    void identify_answers422_whenThePhotoIsUnstorable() throws Exception {
        assertImageRefused(new MockMultipartFile("image", "bomb.png", "image/png", pixelBomb()));
        assertThat(JOURNAL.calls()).as("nothing is spent").isEmpty();

        assertThat(database.counts().violations("IdentificationController.identify.uploadStorable")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void identify_answers422_whenTheStoreRefusesThePhotoBody() throws Exception {
        assertImageRefused(photo(ImageFixtures.corruptBodyPng()));

        assertThat(JOURNAL.calls()).as("the edge passes its header; the journal's store refuses its body").hasSize(1);
        assertThat(requests()).isEmpty();

        assertThat(database.counts().violations("IdentificationController.identify.photoStorable")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void identify_pipelineInvariantViolation_isNotMappedToImageError() {
        IMAGE_STORE.failNextStore(new InvariantViolationException("vision.pipeline", Set.of()));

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

    /** What the journal holds for the signed-in naturalist: the shared test data has no request of theirs. */
    private List<PendingIdentification> requests() {
        return ECOLOGY.journalQuery().identifications().forNaturalist(PAT, PageRequest.console(0)).stream().toList();
    }

    private void assertBusy(RuntimeException busy) throws Exception {
        IMAGE_STORE.failNextStore(busy);

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=BUSY"));

        assertThat(requests()).as("nothing is kept").isEmpty();
    }

    @Test
    void identify_signedInNameThatIsNoName_isAFault_andNothingIsStored() {
        assertThatThrownBy(() -> mockMvc.perform(multipart("/identify").file(photo(ImageFixtures.decodableJpeg()))
                .param("target", TARGET)
                .requestAttr(CURRENT_NATURALIST, "Not A Slug")))
                .hasCauseInstanceOf(InvariantViolationException.class);

        assertThat(database.counts().violations("IdentificationController.identify.naturalist")).hasSize(1);
        assertThat(requests()).as("nothing is kept").isEmpty();
    }

    private void assertImageRefused(MockMultipartFile image) throws Exception {
        List<Path> before = IMAGE_STORE.files();

        mockMvc.perform(multipart("/identify").file(image).param("target", TARGET)
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("That file is not a JPEG, PNG or WebP photo under 20 MB.")));

        assertThat(IMAGE_STORE.files()).as("nothing is stored").isEqualTo(before);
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
}
