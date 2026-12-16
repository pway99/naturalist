package com.naturalist.identification.console;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.IdentifiedSighting;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.vision.UnreadableImageException;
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
import java.util.stream.Stream;

import static com.naturalist.identification.console.IdentificationControllerTestConfig.SIGHTINGS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The shared {@code /identify} page: the form with its target words and examples, every outcome the journal answers
 * (a private sighting of the identified organism, a reply not kept, a refusal), and the edge's own refusals, which
 * stop before the journal is called so nothing is spent.
 */
@WebMvcTest
class IdentificationControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = IdentificationControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final String TARGET = "the orange butterfly";

    private static final String EVIDENCE = "orange wings with black and white tips";

    private static final List<String> LINEAGE = List.of("Animalia", "Arthropoda", "Insecta");

    private static final EntityRef LANDING = new EntityRef(new Insects(), InsectSpeciesName.of("vanessa-cardui"));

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
    void identify_kept_redirectsToNewSighting() throws Exception {
        SightingId id = SightingId.create();
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(id, LANDING, null, Boolean.TRUE));

        mockMvc.perform(identify().param("target", "  " + TARGET + " ").param("notes", "on the lavender")
                .param("capturedAt", "2026-07-04T15:30:00Z")
                .param("location", "backyard, Redding CA")
                .param("areaLat", "1092").param("areaLon", "-2945"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal/sightings/" + NamedValues.value(id)));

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
    void identify_kept_sightingCarriesGridArea() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.TRUE));

        mockMvc.perform(identify().param("target", TARGET).param("location", "backyard, Redding CA")
                .param("areaLat", "1092").param("areaLon", "-2945"))
                .andExpect(status().is3xxRedirection());

        assertThat(SIGHTINGS.calls).singleElement().satisfies(call ->
                assertThat(call.area()).as("the typed cell is the sighting's own area")
                        .isEqualTo(GridCell.of(1092, -2945)));
    }

    @Test
    void identify_kept_noTypedArea_sightingCarriesTheCellFromThePhotosLocation() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.TRUE));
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
    void identify_kept_storesNothingItself() throws Exception {
        long before = storedFiles();
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.TRUE));

        String landed = mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(landed).as("the naturalist lands on their own private sighting, never a rank page")
                .startsWith("/journal/sightings/");
        assertThat(storedFiles()).as("the page stores nothing itself: the photo goes to the journal").isEqualTo(before);
    }

    @Test
    void identify_kept_withoutCaptureTime_isObservedNow() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.TRUE));
        Instant before = Instant.now();

        mockMvc.perform(identify().param("target", TARGET).param("capturedAt", "last tuesday"))
                .andExpect(status().is3xxRedirection());

        assertThat(SIGHTINGS.calls).singleElement().satisfies(call ->
                assertThat(call.observedOn()).as("an unreadable date is carried on without")
                        .isBetween(before, Instant.now()));
        assertThat(database.counts().violations("IdentificationController.identify.capturedAt")).hasSize(1);
    }

    @Test
    void identify_keptWithRoutingNote_flashesTheOneTimeRoutedLine() throws Exception {
        String note = "This is a spider, not an insect: eight legs & two body parts.";
        SightingId id = SightingId.create();
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(id, LANDING, note, Boolean.TRUE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal/sightings/" + NamedValues.value(id)))
                .andExpect(flash().attribute(IdentificationController.ROUTED_ATTRIBUTE, note));
    }

    @Test
    void identify_kept_withoutLocationOrArea_handsTheJournalNull() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.TRUE));

        mockMvc.perform(identify().param("target", TARGET).param("location", "  "))
                .andExpect(status().is3xxRedirection());

        assertThat(SIGHTINGS.calls).singleElement().satisfies(call -> {
            assertThat(call.row().location()).isNull();
            assertThat(call.row().area()).isNull();
            assertThat(call.area()).isNull();
        });
    }

    @Test
    void identify_keptNotCheckedAgainstEol_flashesTheMark() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.FALSE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute(IdentificationController.NOT_CHECKED_ATTRIBUTE, true))
                .andExpect(flash().attribute(IdentificationController.ROUTED_ATTRIBUTE, nullValue()));
    }

    @Test
    void identify_keptWithoutRoutingNote_flashesNothing() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.TRUE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeCount(0));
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
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(SightingId.create(), LANDING, null, Boolean.TRUE));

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
    void identify_invalidRecorded_landsOnTheJournal_andIsCounted() throws Exception {
        // a recorded sighting with no id breaks Recorded's rules: the naturalist lands on their journal, bannerless
        SIGHTINGS.answers(new IdentifiedSighting.Recorded(null, LANDING, "A spider, not an insect.", Boolean.TRUE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attributeCount(0));

        assertThat(database.counts().violationsUnder("IdentificationController.identify.outcome")).isNotEmpty();
    }

    @Test
    void identify_invalidNotKept_rendersNotKeptWithoutTheAnswer_andIsCounted() throws Exception {
        // a not-kept answer with no reason breaks NotKept's rules: the page degrades rather than failing
        SIGHTINGS.answers(new IdentifiedSighting.NotKept(" ", "Vanessa cardui", "painted lady", null, null,
                EVIDENCE, LINEAGE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Not kept")))
                .andExpect(content().string(not(containsString("painted lady"))));

        assertThat(database.counts().violationsUnder("IdentificationController.identify.outcome")).isNotEmpty();
    }

    @Test
    void identify_notKept_pageAsToday() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("REVEALS_ADDRESS", "Vanessa cardui", "painted lady", null,
                "a house number on the porch post", EVIDENCE, LINEAGE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your photo shows a house number on the porch post. "
                        + "We don't keep photos that could show where someone lives. "
                        + "Crop it out or take a closer photo, then try again.")))
                .andExpect(content().string(containsString("painted lady")))
                .andExpect(content().string(containsString("Vanessa cardui")))
                .andExpect(content().string(containsString(EVIDENCE)))
                .andExpect(content().string(containsString("EOL places it in: Animalia › Arthropoda › Insecta")))
                .andExpect(content().string(containsString("Nothing was stored, and the photo was deleted.")));
    }

    @Test
    void identify_noReceiver_rendersCantKeepYet() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("NO_RECEIVER", "Vanessa cardui", "painted lady", null,
                null, EVIDENCE, LINEAGE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The Backyard Naturalist can't keep painted lady yet.")))
                .andExpect(content().string(containsString("Vanessa cardui")))
                .andExpect(content().string(containsString("Animalia › Arthropoda › Insecta")));
    }

    @Test
    void identify_noReceiverUnplaced_saysEolCouldNotPlaceIt() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("NO_RECEIVER", "Vanessa cardui", "painted lady", null,
                null, EVIDENCE, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("EOL could not place it.")));
    }

    @Test
    void identify_noReceiverWithNeitherName_namesItThisOrganism() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("NO_RECEIVER", null, " ", null, null, EVIDENCE, LINEAGE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The Backyard Naturalist can't keep this organism yet.")))
                .andExpect(content().string(containsString("<p>this organism</p>")));
    }

    @Test
    void identify_noReceiverWithoutACommonName_namesItByItsScientificName() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("NO_RECEIVER", "Vanessa cardui", " ", null, null,
                EVIDENCE, LINEAGE));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The Backyard Naturalist can't keep Vanessa cardui yet.")))
                .andExpect(content().string(containsString("<p>Vanessa cardui</p>")));
    }

    @Test
    void identify_notFound_rendersTheTargetTheModelsReplyAndATryAgainLink() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("NOT_FOUND", null, null,
                "I see a daisy & a <leaf>, but no spider.", null, null, null));

        mockMvc.perform(identify().param("target", "the <spider>"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("We couldn't find the &lt;spider&gt; in this photo.")))
                .andExpect(content().string(containsString("The identifier's reply (model-written):")))
                .andExpect(content().string(containsString("I see a daisy &amp; a &lt;leaf&gt;, but no spider.")))
                .andExpect(content().string(containsString("try different words")))
                .andExpect(content().string(not(containsString("<spider>"))));
    }

    @Test
    void identify_notFoundWithoutReply_showsNoReplyLine() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("NOT_FOUND", null, null, null, null, null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("The identifier's reply"))));
    }

    @Test
    void identify_tooMany_rendersGetCloserAndTheModelsReply() throws Exception {
        SIGHTINGS.answers(new IdentifiedSighting.NotKept("TOO_MANY", null, null,
                "There are three bees on the flower.", null, null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Too much in this photo to pick one organism: get closer to the one you mean.")))
                .andExpect(content().string(containsString("There are three bees on the flower.")));
    }

    @Test
    void post_unplaceable_rendersItsOwnCopy() throws Exception {
        SIGHTINGS.throwing(new IdentificationRefused(IdentificationRefused.Reason.UNPLACEABLE, null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("could not be placed in a part of the tree of life")))
                .andExpect(content().string(not(containsString("still used up"))))
                .andExpect(content().string(containsString("This identification counts toward your allowance.")));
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
    void identify_answers422_whenVisionCannotDecodeThePhoto() throws Exception {
        SIGHTINGS.throwing(new UnreadableImageException("image does not decode: image/jpeg", new IOException("broken")));

        assertImageRefused(photo(ImageFixtures.decodableJpeg()));
        assertThat(database.counts().violationsUnder("IdentificationController")).as("no count at the edge").isEmpty();
    }

    @Test
    void identify_pipelineInvariantViolation_isNotMappedToImageError() {
        SIGHTINGS.throwing(new InvariantViolationException("vision.pipeline", Set.of()));

        assertThatThrownBy(() -> mockMvc.perform(identify().param("target", TARGET)))
                .hasRootCauseInstanceOf(InvariantViolationException.class);
    }

    @Test
    void identify_redirectsWithLimitParam_whenBudgetExceeded() throws Exception {
        SIGHTINGS.throwing(new IdentificationRefused(IdentificationRefused.Reason.BUDGET_EXHAUSTED, "MONTHLY",
                Instant.parse("2026-09-01T00:00:00Z")));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=MONTHLY"));
    }

    @Test
    void identify_redirectsWithLimitRate_whenRateLimiterRejects() throws Exception {
        SIGHTINGS.throwing(new IdentificationRefused(IdentificationRefused.Reason.RATE_LIMITED, null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=RATE"));
    }

    @Test
    void identify_redirectsWithLimitBusy_whenTheBulkheadRejects() throws Exception {
        SIGHTINGS.throwing(new IdentificationRefused(IdentificationRefused.Reason.BUSY, null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=BUSY"));
    }

    @Test
    void get_identify_rendersEachLimitCopy() throws Exception {
        Map<String, String> copy = Map.of(
                "PER_USER", "You've reached your daily identification limit.",
                "RATE", "Too many identification requests right now.",
                "BUSY", "Two identifications are already running.",
                "MONTHLY", "Identification is temporarily unavailable due to high demand.");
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

    /** The landing's domain, as a receiver names its own. */
    private record Insects() implements DomainId {
        @Override
        public String value() {
            return "insects";
        }
    }
}
