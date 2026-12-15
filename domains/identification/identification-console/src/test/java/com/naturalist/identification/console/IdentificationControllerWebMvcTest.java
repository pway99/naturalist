package com.naturalist.identification.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.OrganismObservation;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static com.naturalist.identification.console.IdentificationControllerTestConfig.COMMAND;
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
 * The shared {@code /identify} page: the form with its target words and examples, every outcome the pipeline answers
 * (a landing rank, a reply not kept, a refusal), and the edge's own refusals, which stop before the command is called
 * so nothing is spent.
 */
@WebMvcTest
class IdentificationControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = IdentificationControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final String TARGET = "the orange butterfly";

    private static final Identification IDENTIFICATION =
            new Identification(0.9, "a bold pattern on the wing", List.of());
    private static final EntityRef LANDING = new EntityRef(new Insects(), EolTaxonName.of("vanessa-cardui"));

    @Autowired
    MockMvc mockMvc;

    @BeforeEach
    void resetCommand() {
        COMMAND.reset();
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
    void post_received_redirectsToLinkedRank() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, null, true, IDENTIFICATION));

        mockMvc.perform(identify().param("target", "  " + TARGET + " ").param("notes", "on the lavender"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/linked/vanessa-cardui"));

        assertThat(COMMAND.calls).singleElement().satisfies(call -> {
            assertThat(call.target()).as("the words as typed; the command trims").isEqualTo("  " + TARGET + " ");
            assertThat(call.notes()).isEqualTo("on the lavender");
            assertThat(call.naturalist()).isEqualTo(NaturalistName.of("pat-way"));
        });
    }

    @Test
    void post_receivedWithRoutingNote_flashesTheOneTimeRoutedLine() throws Exception {
        String note = "This is a spider, not an insect: eight legs & two body parts.";
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, note, true, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/linked/vanessa-cardui"))
                .andExpect(flash().attribute(IdentificationController.ROUTED_ATTRIBUTE, note))
                .andExpect(flash().attribute(IdentificationController.NOT_CHECKED_ATTRIBUTE, nullValue()));
    }

    @Test
    void post_receivedWithoutRoutingNote_flashesNothing() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, null, true, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(redirectedUrl("/linked/vanessa-cardui"))
                .andExpect(flash().attributeCount(0));
    }

    @Test
    void post_receivedNotCheckedAgainstEol_flashesTheMark() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, null, false, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/linked/vanessa-cardui"))
                .andExpect(flash().attribute(IdentificationController.NOT_CHECKED_ATTRIBUTE, true))
                .andExpect(flash().attribute(IdentificationController.ROUTED_ATTRIBUTE, nullValue()));
    }

    @Test
    void post_receivedWithNoPage_landsOnTheHomePage() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(
                new EntityRef(new Insects(), EolTaxonName.of("unlinked")), null, true, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        assertThat(database.counts().violations("IdentificationController.identify.landingLinked")).hasSize(1);
    }

    @Test
    void post_passesThePostedCellAndMetadataToTheCommand() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, null, true, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET)
                .param("areaLat", "1092").param("areaLon", "-2945")
                .param("location", "backyard, Redding CA")
                .param("capturedAt", "2026-07-04T15:30:00Z"))
                .andExpect(status().is3xxRedirection());

        assertThat(COMMAND.calls).singleElement().satisfies(call -> {
            assertThat(call.area()).isEqualTo(GridCell.of(1092, -2945));
            assertThat(call.metadata().location()).isEqualTo("backyard, Redding CA");
            assertThat(call.metadata().capturedAt()).isEqualTo(Instant.parse("2026-07-04T15:30:00Z"));
        });
    }

    @Test
    void post_noCellPosted_handsTheCommandNull() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, null, true, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET).param("capturedAt", "last tuesday"))
                .andExpect(status().is3xxRedirection());

        // the controller never reads the photo's EXIF: with nothing posted it claims no area, and the command derives one
        assertThat(COMMAND.calls).singleElement().satisfies(call -> {
            assertThat(call.area()).isNull();
            assertThat(call.metadata().capturedAt()).as("an unreadable date is carried on without").isNull();
        });
    }

    @Test
    void post_unreadableCell_redirectsWithAreaError_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("areaLat", "0").param("areaLon", "4320"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=area"));

        assertThat(COMMAND.calls).isEmpty();
        assertThat(database.counts().violationsUnder("IdentificationController.identify.area")).hasSize(1);
    }

    @Test
    void post_notesOverMaxLength_redirectsWithNotesError_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(identify().param("target", TARGET).param("notes", "x".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=notes"));

        assertThat(COMMAND.calls).isEmpty();
        assertThat(database.counts().violations("IdentificationController.identify.notes")).hasSize(1);
    }

    @Test
    void post_signedOut_redirectsToTheForm_andNeverReachesTheCommand() throws Exception {
        mockMvc.perform(multipart("/identify").file(photo(ImageFixtures.decodableJpeg())).param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify"));

        assertThat(COMMAND.calls).isEmpty();
    }

    @Test
    void identify_blankTarget_formErrorNoSpend() throws Exception {
        mockMvc.perform(identify().param("target", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(COMMAND.calls).as("the command is never called, so nothing is spent").isEmpty();
        assertThat(database.counts().violations("IdentificationController.identify.target")).hasSize(1);
    }

    @Test
    void identify_missingTarget_formErrorNoSpend() throws Exception {
        mockMvc.perform(identify())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(COMMAND.calls).isEmpty();
    }

    @Test
    void identify_targetOver200_formError() throws Exception {
        mockMvc.perform(identify().param("target", "a".repeat(201)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?error=target"));

        assertThat(COMMAND.calls).isEmpty();
    }

    @Test
    void identify_target200AfterTrimming_isTaken() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, null, true, IDENTIFICATION));

        mockMvc.perform(identify().param("target", "  " + "a".repeat(200) + "  "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/linked/vanessa-cardui"));

        assertThat(COMMAND.calls).hasSize(1);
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
    void post_invalidReceived_landsOnTheRankWithNoBanner_andIsCounted() throws Exception {
        // a kept photo with no answer to whether EOL checked it breaks Received's rules: it still lands, bannerless
        COMMAND.answers(new IdentificationOutcome.Received(LANDING, "A spider, not an insect.", null, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/linked/vanessa-cardui"))
                .andExpect(flash().attributeCount(0));

        assertThat(database.counts().violationsUnder("IdentificationController.identify.outcome")).isNotEmpty();
    }

    @Test
    void post_invalidReceivedWithNoPage_landsOnTheHomePage() throws Exception {
        COMMAND.answers(new IdentificationOutcome.Received(
                new EntityRef(new Insects(), EolTaxonName.of("unlinked")), null, null, IDENTIFICATION));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attributeCount(0));
    }

    @Test
    void post_invalidOutcome_rendersNotKeptWithoutTheAnswer_andIsCounted() throws Exception {
        // an address reason with no address seen breaks NotKept's rules: the page degrades rather than failing
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.REVEALS_ADDRESS,
                paintedLady(), placement(), null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Not kept")))
                .andExpect(content().string(not(containsString("painted lady"))))
                .andExpect(content().string(not(containsString("Animalia › Arthropoda › Insecta"))));

        assertThat(database.counts().violationsUnder("IdentificationController.identify.outcome")).isNotEmpty();
    }

    @Test
    void post_revealsAddress_rendersNotKeptCopy() throws Exception {
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.REVEALS_ADDRESS,
                paintedLady(), placement(), "a house number on the porch post", null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your photo shows a house number on the porch post. "
                        + "We don't keep photos that could show where someone lives. "
                        + "Crop it out or take a closer photo, then try again.")))
                .andExpect(content().string(containsString("painted lady")))
                .andExpect(content().string(containsString("Vanessa cardui")))
                .andExpect(content().string(containsString("Animalia › Arthropoda › Insecta")));
    }

    @Test
    void post_noReceiver_rendersCantKeepYet() throws Exception {
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NO_RECEIVER,
                paintedLady(), placement(), null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The Backyard Naturalist can't keep painted lady yet.")))
                .andExpect(content().string(containsString("Vanessa cardui")))
                .andExpect(content().string(containsString("Animalia › Arthropoda › Insecta")));
    }

    @Test
    void post_noReceiverWithoutACommonName_namesItByItsScientificName() throws Exception {
        ProposedAnswer lady = paintedLady();
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NO_RECEIVER,
                new ProposedAnswer(lady.lineage(), lady.identifiedRank(), " ", lady.description(),
                        lady.features(), lady.confidence(), lady.evidence(), lady.alternatives(),
                        lady.sightingNotes(), lady.referenceUrl(), lady.routingNote(), lady.extrasJson()),
                placement(), null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The Backyard Naturalist can't keep Vanessa cardui yet.")))
                .andExpect(content().string(containsString("<p>Vanessa cardui</p>")));
    }

    @Test
    void post_noReceiverUnplaced_saysEolCouldNotPlaceIt() throws Exception {
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NO_RECEIVER,
                paintedLady(), null, null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("EOL could not place it.")));
    }

    @Test
    void post_notFound_rendersTheTargetTheModelsReplyAndATryAgainLink() throws Exception {
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null, null,
                "I see a daisy & a <leaf>, but no spider."));

        mockMvc.perform(identify().param("target", "the <spider>"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("We couldn't find the &lt;spider&gt; in this photo.")))
                .andExpect(content().string(containsString("The identifier's reply (model-written):")))
                .andExpect(content().string(containsString("I see a daisy &amp; a &lt;leaf&gt;, but no spider.")))
                .andExpect(content().string(containsString("try different words")))
                .andExpect(content().string(not(containsString("<spider>"))));
    }

    @Test
    void post_notFoundWithoutReply_showsNoReplyLine() throws Exception {
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null, null,
                null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("The identifier's reply"))));
    }

    @Test
    void post_tooMany_rendersGetCloserAndTheModelsReply() throws Exception {
        COMMAND.answers(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.TOO_MANY, null, null, null,
                "There are three bees on the flower."));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Too much in this photo to pick one organism: get closer to the one you mean.")))
                .andExpect(content().string(containsString("There are three bees on the flower.")));
    }

    @Test
    void post_unplaceable_rendersItsOwnCopy() throws Exception {
        COMMAND.throwing(new IdentificationRefused(IdentificationRefused.Reason.UNPLACEABLE, null, null));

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
        assertThat(COMMAND.calls).as("nothing is spent").isEmpty();
    }

    @Test
    void identify_answers422_whenThePhotoIsUnstorable() throws Exception {
        assertImageRefused(new MockMultipartFile("image", "bomb.png", "image/png", pixelBomb()));
        assertThat(COMMAND.calls).as("nothing is spent").isEmpty();
    }

    @Test
    void identify_answers422_whenTheStoreRefusesThePhotoBody() throws Exception {
        COMMAND.throwing(new ImageRefusedException("ImageStore.store", Set.of()));

        assertImageRefused(photo(ImageFixtures.corruptBodyPng()));
    }

    @Test
    void identify_answers422_whenVisionCannotDecodeThePhoto() throws Exception {
        COMMAND.throwing(new UnreadableImageException("image does not decode: image/jpeg", new IOException("broken")));

        assertImageRefused(photo(ImageFixtures.decodableJpeg()));
        assertThat(database.counts().violationsUnder("IdentificationController")).as("no count at the edge").isEmpty();
    }

    @Test
    void identify_pipelineInvariantViolation_isNotMappedToImageError() {
        COMMAND.throwing(new InvariantViolationException("vision.pipeline", Set.of()));

        assertThatThrownBy(() -> mockMvc.perform(identify().param("target", TARGET)))
                .hasRootCauseInstanceOf(InvariantViolationException.class);
    }

    @Test
    void identify_redirectsWithLimitParam_whenBudgetExceeded() throws Exception {
        COMMAND.throwing(new IdentificationRefused(IdentificationRefused.Reason.BUDGET_EXHAUSTED, "MONTHLY",
                Instant.parse("2026-09-01T00:00:00Z")));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=MONTHLY"));
    }

    @Test
    void identify_redirectsWithLimitRate_whenRateLimiterRejects() throws Exception {
        COMMAND.throwing(new IdentificationRefused(IdentificationRefused.Reason.RATE_LIMITED, null, null));

        mockMvc.perform(identify().param("target", TARGET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify?limit=RATE"));
    }

    @Test
    void identify_redirectsWithLimitBusy_whenTheBulkheadRejects() throws Exception {
        COMMAND.throwing(new IdentificationRefused(IdentificationRefused.Reason.BUSY, null, null));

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

    /** The model's answer: only what the not-kept page shows is filled. */
    private static ProposedAnswer paintedLady() {
        return new ProposedAnswer(
                new EolProposedLineage("Animalia", "Insecta", "Lepidoptera", "Nymphalidae", "Vanessa",
                        "Vanessa cardui"),
                "SPECIES", "painted lady",
                new Description("A butterfly.", "An orange butterfly.", "A migratory nymphalid.",
                        "Vanessa cardui, a cosmopolitan nymphalid."),
                List.of(), 0.9, "orange wings with black and white tips",
                List.of(), null, null, null, Map.of());
    }

    /** EOL placed it in Insecta, through Animalia and Arthropoda. */
    private static EolPlacement placement() {
        List<EolTaxon> taxa = List.of(taxon(1, "Animalia"), taxon(2, "Arthropoda"), taxon(3, "Insecta"));
        return new EolPlacement(taxa.getLast(), EolLineage.of(taxa), List.of(), EolReleaseName.of("dh-3-2"));
    }

    private static EolTaxon taxon(int id, String canonicalName) {
        return new EolTaxon(EolTaxonName.fromTaxonId("EOL-%012d".formatted(id)), null, canonicalName,
                canonicalName, null, null, EolPageId.of("1"), null, new EolProvenance("dh", "test", null));
    }

    /** The landing's domain, as a receiver names its own. */
    private record Insects() implements DomainId {
        @Override
        public String value() {
            return "insects";
        }
    }
}
