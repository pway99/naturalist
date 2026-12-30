package com.naturalist.vertebrates;

import org.junit.jupiter.api.Test;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.journal.EcologyRecordingJournalQuery;
import com.naturalist.ecology.journal.EcologySightingPhotoTestEntitySource;
import com.naturalist.ecology.journal.EcologySightingTestEntitySource;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.PhotoShare;
import com.naturalist.ecology.journal.ShareStatus;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every vertebrate rank page carries a private section, "Your journal (only you see this)", for the signed-in naturalist:
 * their own sightings with exactly that rank as a participant, newest first, with the photos tagged with it. Signed
 * out there is no section and no journal read; another naturalist's sightings never appear.
 */
@WebMvcTest
class VertebratesYourJournalWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = VertebratesControllerTestConfig.DATABASE;

    private static final EcologyRecordingJournalQuery RECORDED_JOURNAL = VertebratesControllerTestConfig.RECORDED_JOURNAL;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String HEADING = "Your journal (only you see this)";
    /** Has no sighting in the shared data, so the journal holds only what each test puts there. */
    private static final NaturalistName ME = NaturalistName.of("journal-keeper");
    private static final NaturalistName SOMEONE_ELSE = NaturalistName.of("someone-else");

    @Autowired
    MockMvc mockMvc;

    /** Each rank page, one per rank, and the rank it shows. */
    static Stream<Arguments> rankPages() {
        return Stream.of(
                Arguments.of("/vertebrates/orders/squamata", VertebrateOrderName.of("squamata")),
                Arguments.of("/vertebrates/families/corvidae", VertebrateFamilyName.of("corvidae")),
                Arguments.of("/vertebrates/genera/sceloporus", VertebrateGenusName.of("sceloporus")),
                Arguments.of("/vertebrates/sceloporus-occidentalis", VertebrateSpeciesName.of("sceloporus-occidentalis")));
    }

    @BeforeEach
    void forgetTheJournal() {
        RECORDED_JOURNAL.forget();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_signedIn_showsOwnSightings(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        Sighting older = sighting(ME, rank, Instant.parse("2026-06-01T17:00:00Z"));
        Sighting newer = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        SightingPhoto tagged = photo(newer, List.of(rank));
        SightingPhoto untagged = photo(newer, List.of());
        inJournal(older);
        inJournal(newer, tagged, untagged);

        String html = mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(HEADING)))
                .andExpect(content().string(containsString("href=\"" + href(newer) + "\"")))
                .andExpect(content().string(containsString("href=\"" + href(older) + "\"")))
                .andExpect(content().string(containsString(">14 Dec 2026</a>")))
                .andExpect(content().string(containsString(
                        "src=\"/photos/" + NamedValues.value(tagged.photo()) + "/tile\"")))
                .andExpect(content().string(not(containsString(NamedValues.value(untagged.photo()).toString()))))
                .andReturn().getResponse().getContentAsString();
        assertThat(html.indexOf(href(newer))).as("newest first on %s", url)
                .isLessThan(html.indexOf(href(older)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_anonymous_noJournalSection(String url, EntityName name) throws Exception {
        inJournal(sighting(ME, new EntityRef(new VertebratesDomain(), name), Instant.now()));

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(HEADING))));
        assertThat(RECORDED_JOURNAL.reads()).as("a signed-out page reads no journal").isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_otherNaturalistsSightings_neverShown(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        Sighting theirs = sighting(SOMEONE_ELSE, rank, Instant.now());
        inJournal(theirs, photo(theirs, List.of(rank)));

        mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(HEADING)))
                .andExpect(content().string(not(containsString(NamedValues.value(theirs.id()).toString()))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_signedIn_pagesOnJournalPage(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        int pageSize = PageRequest.console(0).pageSize();
        for (int day = 0; day <= pageSize; day++) {
            inJournal(sighting(ME, rank, Instant.parse("2026-01-01T17:00:00Z").plus(Duration.ofDays(day))));
        }
        Sighting oldest = sighting(ME, rank, Instant.parse("2025-01-01T17:00:00Z"));
        inJournal(oldest);

        mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"" + url + "?journalPage=1\"")))
                .andExpect(content().string(not(containsString(href(oldest)))));
        mockMvc.perform(get(url).param("journalPage", "1").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(href(oldest))))
                .andExpect(content().string(containsString("href=\"" + url + "?journalPage=0\"")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_hugeJournalPage_readsTheFirstPage(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        Sighting mine = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        inJournal(mine);

        mockMvc.perform(get(url).param("journalPage", String.valueOf(Integer.MAX_VALUE))
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(href(mine))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_privatePhoto_offersShareOnThisPage(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        Sighting mine = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        SightingPhoto tagged = photo(mine, List.of(rank));
        inJournal(mine, tagged);

        mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME))
                .requestAttr("naturalistCsrfParam", "_csrf").requestAttr("naturalistCsrfToken", "token-123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"" + shareAction(tagged) + "\"")))
                .andExpect(content().string(containsString(
                        "name=\"subject\" value=\"" + encoded(rank) + "\"")))
                .andExpect(content().string(containsString("name=\"back\" value=\"" + url + "\"")))
                .andExpect(content().string(containsString("name=\"_csrf\" value=\"token-123\"")))
                .andExpect(content().string(containsString("Share on this page")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_submittedPhoto_showsSubmittedForReview_andNoButton(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        Sighting mine = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        SightingPhoto submitted = photo(mine, List.of(rank), PhotoShare.submitted(rank, Instant.now()));
        inJournal(mine, submitted);

        mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Submitted for review")))
                .andExpect(content().string(not(containsString(shareAction(submitted)))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_sharedPhoto_showsShared_andNoButton(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        Sighting mine = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        Instant submittedOn = Instant.parse("2026-12-14T18:00:00Z");
        SightingPhoto shared = photo(mine, List.of(rank),
                new PhotoShare(rank, ShareStatus.SHARED, submittedOn, submittedOn.plusSeconds(60), null));
        inJournal(mine, shared);

        mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">Shared</p>")))
                .andExpect(content().string(not(containsString(shareAction(shared)))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_returnedPhoto_showsTheNoteAndTheButtonAgain(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new VertebratesDomain(), name);
        Sighting mine = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        Instant submittedOn = Instant.parse("2026-12-14T18:00:00Z");
        SightingPhoto returned = photo(mine, List.of(rank),
                new PhotoShare(rank, ShareStatus.RETURNED, submittedOn, submittedOn.plusSeconds(60), "Out of focus."));
        inJournal(mine, returned);

        mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Returned: Out of focus.")))
                .andExpect(content().string(containsString("action=\"" + shareAction(returned) + "\"")));
    }

    private static SightingPhoto photo(Sighting of, List<EntityRef> shows, PhotoShare share) {
        return new SightingPhoto(SightingPhotoId.create(), of.id(), Instant.now(), PhotoId.create(), shows, share);
    }

    private static String shareAction(SightingPhoto photo) {
        return "/journal/photos/" + NamedValues.value(photo.id()) + "/share";
    }

    /** The journal's posted form of a reference, {@code domain|RANK|name}. */
    private static String encoded(EntityRef ref) {
        return ref.domain().value() + "|" + ((VertebrateRankName) ref.name()).rank().name() + "|" + NamedValues.value(ref.name());
    }

    private static Sighting sighting(NaturalistName observedBy, EntityRef subject, Instant observedOn) {
        return new Sighting(SightingId.create(), observedBy, List.of(new Participant(subject, null, null)), List.of(),
                observedOn, null, null, null, null, null);
    }

    private static SightingPhoto photo(Sighting of, List<EntityRef> shows) {
        return new SightingPhoto(SightingPhotoId.create(), of.id(), Instant.now(), PhotoId.create(), shows, null);
    }

    private static String href(Sighting sighting) {
        return "/journal/sightings/" + NamedValues.value(sighting.id());
    }

    /** Puts {@code sighting} and its photos in the journal's in-memory tables, which the database extension resets per test. */
    private static void inJournal(Sighting sighting, SightingPhoto... photosOfIt) {
        database.getNamed(EcologySightingTestEntitySource.class).insert(sighting);
        for (SightingPhoto photo : photosOfIt) {
            database.getNamed(EcologySightingPhotoTestEntitySource.class).insert(photo);
        }
    }

    @Test
    void rankPage_aJournalPageBelowTheFirst_isCountedUnderThePageThatWasAsked() throws Exception {
        mockMvc.perform(get("/vertebrates/orders/squamata").param("journalPage", "-1")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk());

        assertThat(database.counts().violations("VertebratesController.addYourJournal.journalPage")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }
}
