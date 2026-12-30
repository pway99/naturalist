package com.naturalist.identification.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.identification.RankPhoto;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.observability.ObserverCount;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.naturalist.identification.console.IdentificationControllerTestConfig.CALIFORNIA_PIPEVINE;
import static com.naturalist.identification.console.IdentificationControllerTestConfig.IDENTIFICATION;
import static com.naturalist.identification.console.IdentificationControllerTestConfig.SUNFLOWER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The page that moves a catalogue photo to the organism it really shows, over the real command and query: who sees
 * it, what it posts, where a move lands, and what each refusal says while keeping what was typed. Who may post at
 * all is the app's security chain, tested in management-console.
 */
@WebMvcTest
class RankPhotoControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = IdentificationControllerTestConfig.DATABASE;

    private static final String ADMIN_ATTRIBUTE = "naturalistAdmin";
    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    /** photos.json: a public catalogue photo no naturalist owns. */
    private static final String PHOTO = "019b2a00-0003-7000-8000-000000000003";
    private static final String PIPEVINE_QUERY = "?domain=plants&rank=SPECIES&name=aristolochia-californica";
    private static final String MOVE = "/rank-photos/" + PHOTO + "/move" + PIPEVINE_QUERY;

    private static final String ADDER = "patrick-way";
    /** Late on 9 May in the garden, already 10 May in UTC. */
    private static final Instant SEEN_ON = Instant.parse("2026-05-10T03:15:42Z");
    private static final String SEEN_DAY = "2026-05-09";
    private static final String OLD_PLACE = "east trellis wall";
    private static final String OLD_NOTES = "pipevine in flower";

    private static final String SUNFLOWER_VALUE = "plants|SPECIES|helianthus-annuus";
    /** Polistes aurifer in the EOL slice. */
    private static final String INSECT_PAGE = "https://eol.org/pages/985049";
    private static final String ONE_TARGET = "Choose an organism or give its EOL page, not both.";
    private static final String BAD_LINKS = "Give exactly one EOL page, and at most ten links in all.";
    private static final String BAD_DAY = "Give the day it was seen, not a day to come.";

    @Autowired
    MockMvc mockMvc;

    @BeforeEach
    void forget() {
        IDENTIFICATION.forget();
        IDENTIFICATION.plantPhotos().catalogue(CALIFORNIA_PIPEVINE).catalogue(SUNFLOWER);
    }

    // ----- the form -----

    @Test
    void form_showsOldPlaceAndNotesBesideEmptyFields() throws Exception {
        placeSighted();

        mockMvc.perform(admin(get(MOVE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>Move this photo</h1>")))
                .andExpect(content().string(containsString("Aristolochia californica")))
                .andExpect(content().string(containsString("/photos/" + PHOTO + "/tile")))
                .andExpect(content().string(containsString("action=\"" + HtmlUtils.htmlEscape(MOVE) + "\"")))
                .andExpect(content().string(containsString("was: " + OLD_PLACE)))
                .andExpect(content().string(containsString("was: " + OLD_NOTES)))
                .andExpect(content().string(containsString("The old place and notes are not kept.")))
                .andExpect(content().string(containsString("name=\"seenOn\" value=\"" + SEEN_DAY + "\"")))
                .andExpect(content().string(containsString("name=\"where\" value=\"\"")))
                .andExpect(content().string(not(containsString(OLD_NOTES + "</textarea>"))))
                .andExpect(content().string(containsString("Move photo")))
                .andExpect(content().string(not(containsString("role=\"alert\""))));
    }

    @Test
    void form_photoWithoutObservation_hasNoSightingFields() throws Exception {
        placeUnsighted();

        mockMvc.perform(admin(get(MOVE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"links\"")))
                .andExpect(content().string(not(containsString("name=\"seenOn\""))))
                .andExpect(content().string(not(containsString("name=\"where\""))))
                .andExpect(content().string(not(containsString("name=\"notes\""))))
                .andExpect(content().string(not(containsString("are not kept"))));
    }

    @Test
    void form_everyFieldHasALabel() throws Exception {
        placeSighted();

        String page = mockMvc.perform(admin(get(MOVE))).andReturn().getResponse().getContentAsString();

        for (String field : new String[]{"organism-search", "links", "seenOn", "where", "notes"}) {
            assertThat(page).contains("<label for=\"" + field + "\">").contains("id=\"" + field + "\"");
        }
    }

    @Test
    void form_theNaturalistWhoAddedIt_seesIt() throws Exception {
        placeSighted();

        mockMvc.perform(naturalist(get(MOVE), ADDER)).andExpect(status().isOk());
    }

    @Test
    void form_anotherNaturalist_is404() throws Exception {
        placeSighted();

        mockMvc.perform(naturalist(get(MOVE), "delia-durrell"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString(OLD_PLACE))));
    }

    @Test
    void form_neitherAdminNorNaturalist_is404() throws Exception {
        placeSighted();

        mockMvc.perform(get(MOVE)).andExpect(status().isNotFound());
        mockMvc.perform(post(MOVE).param("to", SUNFLOWER_VALUE)).andExpect(status().isNotFound());
        assertNotMoved();
    }

    @ParameterizedTest
    @MethodSource("malformedAddresses")
    void malformedAddress_is404(String address) throws Exception {
        placeSighted();

        mockMvc.perform(admin(get(address))).andExpect(status().isNotFound());
        mockMvc.perform(admin(post(address)).param("to", SUNFLOWER_VALUE)).andExpect(status().isNotFound());
        assertNotMoved();
    }

    static Stream<String> malformedAddresses() {
        String photo = "/rank-photos/" + PHOTO + "/move";
        return Stream.of(
                "/rank-photos/not-an-id/move" + PIPEVINE_QUERY,
                photo,
                photo + "?domain=minerals&rank=SPECIES&name=aristolochia-californica",
                photo + "?domain=plants&rank=CRYSTAL&name=aristolochia-californica",
                photo + "?domain=plants&rank=SPECIES&name=Not a slug");
    }

    // ----- moves -----

    @Test
    void move_toOrganism_landsOnItsPageWithNotice() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("links", "")
                .param("seenOn", "2026-05-01").param("where", " front yard ").param("notes", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/plants/helianthus-annuus"))
                .andExpect(flash().attribute("photoNotice", "Photo moved from Aristolochia californica."));

        assertThat(IDENTIFICATION.plantPhotos().photosOn(CALIFORNIA_PIPEVINE)).isEmpty();
        assertThat(IDENTIFICATION.plantPhotos().photosOn(SUNFLOWER)).singleElement()
                .extracting(RankPhoto::sighted)
                .as("the changed day starts at midnight in the garden; a blank note is no note")
                .isEqualTo(new RankPhoto.Sighted(NaturalistName.of(ADDER), Instant.parse("2026-05-01T07:00:00Z"),
                        "front yard", null));
    }

    @Test
    void move_photoWithoutObservation_needsNoDay() throws Exception {
        placeUnsighted();

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE))
                .andExpect(redirectedUrl("/plants/helianthus-annuus"));

        assertThat(IDENTIFICATION.plantPhotos().photosOn(SUNFLOWER)).singleElement()
                .extracting(RankPhoto::sighted).isNull();
    }

    @Test
    void move_toEolPage() throws Exception {
        placeSighted();
        EntityRef landed = IDENTIFICATION.insectReceiver().ref();

        mockMvc.perform(naturalist(post(MOVE), ADDER).param("to", "")
                .param("links", INSECT_PAGE + "\nhttps://bugguide.net/node/view/1838146")
                .param("seenOn", SEEN_DAY).param("where", "").param("notes", "on the fence"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/" + landed.displayLabel()))
                .andExpect(flash().attribute("photoNotice", "Photo moved from Aristolochia californica."));

        assertThat(IDENTIFICATION.insectReceiver().pages()).as("the rank was created").hasSize(1);
        assertThat(IDENTIFICATION.insectPhotos().photosOn(landed)).hasSize(1);
        assertThat(IDENTIFICATION.plantPhotos().photosOn(CALIFORNIA_PIPEVINE)).isEmpty();
    }

    @Test
    void move_unchangedDay_keepsTheInstant() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("seenOn", SEEN_DAY))
                .andExpect(status().is3xxRedirection());

        assertThat(IDENTIFICATION.plantPhotos().photosOn(SUNFLOWER)).singleElement()
                .satisfies(moved -> assertThat(moved.sighted().observedOn()).isEqualTo(SEEN_ON));
    }

    /** The same move posted again once the first has finished: the photo is on the target already. */
    @Test
    void move_submittedAgain_landsOnTheSamePage() throws Exception {
        placeSighted();
        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("seenOn", SEEN_DAY));

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("seenOn", SEEN_DAY))
                .andExpect(redirectedUrl("/plants/helianthus-annuus"));

        assertThat(IDENTIFICATION.plantPhotos().photosOn(SUNFLOWER)).hasSize(1);
    }

    @Test
    void move_anotherNaturalist_is404() throws Exception {
        placeSighted();

        mockMvc.perform(naturalist(post(MOVE), "delia-durrell").param("to", SUNFLOWER_VALUE)
                .param("seenOn", SEEN_DAY))
                .andExpect(status().isNotFound());
        mockMvc.perform(naturalist(post(MOVE), "delia-durrell"))
                .andExpect(status().isNotFound());

        assertNotMoved();
    }

    /** These targets are refused before the command asks who may move the photo: an outsider still learns nothing. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("targetsRefusedFirst")
    void move_anotherNaturalist_refusedTarget_is404(String why, String to, String links) throws Exception {
        placeSighted();

        mockMvc.perform(naturalist(post(MOVE), "delia-durrell").param("to", to).param("links", links)
                .param("seenOn", SEEN_DAY))
                .andExpect(status().isNotFound());

        assertNotMoved();
    }

    static Stream<Arguments> targetsRefusedFirst() {
        return Stream.of(
                arguments("the same rank", "plants|SPECIES|aristolochia-californica", ""),
                arguments("unknown page", "", "999999999"));
    }

    // ----- refusals -----

    /** The page's stylesheet draws an error box for a div only. */
    @Test
    void move_refused_isDrawnAsAnError() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("seenOn", SEEN_DAY))
                .andExpect(content().string(containsString("<div class=\"error\" role=\"alert\">" + ONE_TARGET)));
    }

    @Test
    void move_refusedWithNothingChosen_keepsTheSearchText() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("search", "helian \"thus").param("seenOn", SEEN_DAY))
                .andExpect(content().string(containsString("role=\"alert\">" + ONE_TARGET)))
                .andExpect(content().string(containsString("name=\"to\" value=\"\"")))
                .andExpect(content().string(containsString("name=\"search\" value=\"helian &#34;thus\"")));
    }

    /** The search itself cuts a longer term, so the form shows what was searched for. */
    @Test
    void move_refusedWithAnOverlongSearch_showsItCut() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("search", "h".repeat(101)).param("seenOn", SEEN_DAY))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"search\" value=\"" + "h".repeat(100) + "\"")));

        assertThat(database.counts().violations("RankPhotoController.move.search"))
                .extracting(ObserverCount::level).containsExactly("info");
    }

    @Test
    void move_refusedWithAnOrganismChosen_showsTheChosenOne() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("search", "helian")
                .param("seenOn", ""))
                .andExpect(content().string(containsString("role=\"alert\">" + BAD_DAY)))
                .andExpect(content().string(containsString("name=\"search\" value=\"helianthus annuus\"")));
    }

    @Test
    void move_bothTargets_keepsWhatWasTyped() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("links", INSECT_PAGE)
                .param("seenOn", "2026-05-01").param("where", "front <yard>").param("notes", "Rose Marie"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">" + ONE_TARGET)))
                .andExpect(content().string(containsString("name=\"to\" value=\"" + SUNFLOWER_VALUE + "\"")))
                .andExpect(content().string(containsString("value=\"helianthus annuus\"")))
                .andExpect(content().string(containsString(INSECT_PAGE + "</textarea>")))
                .andExpect(content().string(containsString("name=\"seenOn\" value=\"2026-05-01\"")))
                .andExpect(content().string(containsString("name=\"where\" value=\"front &lt;yard>\"")))
                .andExpect(content().string(containsString("Rose Marie</textarea>")))
                .andExpect(content().string(containsString("was: " + OLD_PLACE)));

        assertNotMoved();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refusals")
    void move_refused_saysWhy(String why, String to, String links, String seenOn, String text) throws Exception {
        placeSighted();

        assertRefused(to, links, seenOn, text);
    }

    static Stream<Arguments> refusals() {
        String tooMany = INSECT_PAGE + IntStream.rangeClosed(1, 10)
                .mapToObj(n -> " https://example.org/" + n)
                .collect(Collectors.joining());
        return Stream.of(
                arguments("no target", "", "", SEEN_DAY, ONE_TARGET),
                arguments("an organism that cannot be read", "plants|SPECIES", "", SEEN_DAY, ONE_TARGET),
                arguments("the same rank", "plants|SPECIES|aristolochia-californica", "", SEEN_DAY,
                        "The photo is already on that page."),
                arguments("not catalogued", "insects|SPECIES|apis-mellifera", "", SEEN_DAY,
                        "That organism is not in the catalogue. Give its EOL page instead."),
                arguments("unknown page", "", "999999999", SEEN_DAY, "EOL has no such page."),
                arguments("unidentifiable rank", "", "698", SEEN_DAY,
                        "That EOL page must be an order, family, genus or species."),
                arguments("no receiver", "", "2911477", SEEN_DAY,
                        "That EOL page is not an insect, arachnid, bird, reptile or plant."),
                arguments("no EOL page", "", "https://bugguide.net/node/view/1838146", SEEN_DAY, BAD_LINKS),
                arguments("eleven links", "", tooMany, SEEN_DAY, BAD_LINKS),
                arguments("not a link", "", INSECT_PAGE + " nonsense", SEEN_DAY, BAD_LINKS),
                arguments("no day", SUNFLOWER_VALUE, "", "", BAD_DAY),
                arguments("an unreadable day", SUNFLOWER_VALUE, "", "last May", BAD_DAY),
                arguments("tomorrow", SUNFLOWER_VALUE, "",
                        LocalDate.now(JournalSettings.GARDEN).plusDays(1).toString(), BAD_DAY));
    }

    @Test
    void move_receiverRefusesThePage_saysTryAgain_andNeverWhy() throws Exception {
        placeSighted();
        IDENTIFICATION.insectReceiver().refusePage(new IllegalStateException("growthHabitNamed"));

        mockMvc.perform(admin(post(MOVE)).param("links", INSECT_PAGE).param("seenOn", SEEN_DAY))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">The photo was not moved. Try again.")))
                .andExpect(content().string(containsString(INSECT_PAGE + "</textarea>")))
                .andExpect(content().string(not(containsString("growthHabitNamed"))));
        assertNotMoved();
    }

    /** Kept on the target, not yet off the old rank: the same form submitted again finishes the move. */
    @Test
    void move_failsPartWay_isFinishedByTheSameForm() throws Exception {
        placeSighted();
        IDENTIFICATION.plantPhotos().failNextRemove(new IllegalStateException("the store is down"));

        assertRefusedText(SUNFLOWER_VALUE, "", SEEN_DAY, "The photo was not moved. Try again.");
        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("seenOn", SEEN_DAY))
                .andExpect(redirectedUrl("/plants/helianthus-annuus"));

        assertThat(IDENTIFICATION.plantPhotos().photosOn(CALIFORNIA_PIPEVINE)).isEmpty();
        assertThat(IDENTIFICATION.plantPhotos().photosOn(SUNFLOWER)).hasSize(1);
    }

    /** The page always posts a day for a photo that has a sighting: only a crafted request leaves it out. */
    @Test
    void move_sightedPhotoPostedWithoutADay_asksForTheDay() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">" + BAD_DAY)))
                .andExpect(content().string(containsString("was: " + OLD_PLACE)));
        assertNotMoved();
    }

    @Test
    void move_placeOrNotesTooLong_isRefused() throws Exception {
        placeSighted();

        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("seenOn", SEEN_DAY)
                .param("where", "x".repeat(201)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">Say where in at most 200 characters.")));
        mockMvc.perform(admin(post(MOVE)).param("to", SUNFLOWER_VALUE).param("seenOn", SEEN_DAY)
                .param("notes", "x".repeat(100_000)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">Notes can be at most ")));
        assertNotMoved();
    }

    // ----- the organism search -----

    @Test
    void organisms_answersAnAdmin() throws Exception {
        mockMvc.perform(admin(get("/rank-photos/organisms")).param("q", "helianthus"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].domain").value("plants"))
                .andExpect(jsonPath("$[0].rank").value("SPECIES"))
                .andExpect(jsonPath("$[0].name").value("helianthus-annuus"))
                .andExpect(jsonPath("$[0].label").value("helianthus annuus (species, plants)"))
                .andExpect(jsonPath("$[0].value").value(SUNFLOWER_VALUE));
    }

    @Test
    void organisms_answersANaturalist_andNothingForABlankSearch() throws Exception {
        mockMvc.perform(naturalist(get("/rank-photos/organisms"), ADDER).param("q", "battus"))
                .andExpect(jsonPath("$[0].value").value("insects|SPECIES|battus-philenor"));
        assertNoOrganisms(naturalist(get("/rank-photos/organisms"), ADDER).param("q", " "));
        assertNoOrganisms(naturalist(get("/rank-photos/organisms"), ADDER));

        assertThat(database.counts().violations("RankPhotoController.organisms.q"))
                .extracting(ObserverCount::level).containsExactly("info", "info");
    }

    @Test
    void organisms_anonymous_is401() throws Exception {
        mockMvc.perform(get("/rank-photos/organisms").param("q", "helianthus"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(""));
    }

    // ----- helpers -----

    private void assertNoOrganisms(MockHttpServletRequestBuilder search) throws Exception {
        mockMvc.perform(search)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(0));
    }

    private void assertRefused(String to, String links, String seenOn, String text) throws Exception {
        assertRefusedText(to, links, seenOn, text);
        assertNotMoved();
    }

    private void assertRefusedText(String to, String links, String seenOn, String text) throws Exception {
        mockMvc.perform(admin(post(MOVE)).param("to", to).param("links", links).param("seenOn", seenOn)
                .param("where", "front yard").param("notes", "Rose Marie"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">" + text)))
                .andExpect(content().string(containsString("Rose Marie</textarea>")));
    }

    private static void assertNotMoved() {
        assertThat(IDENTIFICATION.plantPhotos().photosOn(CALIFORNIA_PIPEVINE)).hasSize(1);
        assertThat(IDENTIFICATION.plantPhotos().photosOn(SUNFLOWER)).isEmpty();
        assertThat(IDENTIFICATION.insectPhotos().kept()).isEmpty();
    }

    private static void placeSighted() {
        place(new RankPhoto.Sighted(NaturalistName.of(ADDER), SEEN_ON, OLD_PLACE, OLD_NOTES));
    }

    private static void placeUnsighted() {
        place(null);
    }

    private static void place(RankPhoto.@Nullable Sighted sighted) {
        IDENTIFICATION.plantPhotos().place(new RankPhoto(CALIFORNIA_PIPEVINE, PhotoId.of(UUID.fromString(PHOTO)),
                Instant.parse("2026-05-09T23:38:37Z"), sighted));
    }

    private static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder request) {
        return request.requestAttr(ADMIN_ATTRIBUTE, true);
    }

    private static MockHttpServletRequestBuilder naturalist(MockHttpServletRequestBuilder request, String name) {
        return request.requestAttr(CURRENT_NATURALIST, name);
    }
}
