package com.naturalist.arachnids;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.naturalist.NaturalistName;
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
 * Every arachnid rank page carries a private section, "Your journal (only you see this)", for the signed-in naturalist:
 * their own sightings with exactly that rank as a participant, newest first, with the photos tagged with it. Signed
 * out there is no section and no journal read; another naturalist's sightings never appear.
 */
@WebMvcTest
class ArachnidsYourJournalWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    private static final ArachnidsJournalQueryFake JOURNAL = ArachnidsControllerTestConfig.JOURNAL;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String HEADING = "Your journal (only you see this)";
    private static final NaturalistName ME = NaturalistName.of("patrick-way");
    private static final NaturalistName SOMEONE_ELSE = NaturalistName.of("someone-else");

    @Autowired
    MockMvc mockMvc;

    /** Each rank page, one per rank, and the rank it shows. */
    static Stream<Arguments> rankPages() {
        return Stream.of(
                Arguments.of("/arachnids/orders/araneae", ArachnidOrderName.of("araneae")),
                Arguments.of("/arachnids/families/araneidae", ArachnidFamilyName.of("araneidae")),
                Arguments.of("/arachnids/genera/argiope", ArachnidGenusName.of("argiope")),
                Arguments.of("/arachnids/argiope-aurantia", ArachnidSpeciesName.of("argiope-aurantia")));
    }

    @BeforeEach
    void forgetTheJournal() {
        JOURNAL.reset();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_signedIn_showsOwnSightings(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new ArachnidsDomain(), name);
        Sighting older = sighting(ME, rank, Instant.parse("2026-06-01T17:00:00Z"));
        Sighting newer = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        SightingPhoto tagged = photo(newer, List.of(rank));
        SightingPhoto untagged = photo(newer, List.of());
        JOURNAL.add(older);
        JOURNAL.add(newer, tagged, untagged);

        String html = mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(HEADING)))
                .andExpect(content().string(containsString("href=\"" + href(newer) + "\"")))
                .andExpect(content().string(containsString("href=\"" + href(older) + "\"")))
                .andExpect(content().string(containsString(">14 Dec 2026</a>")))
                .andExpect(content().string(containsString(
                        "src=\"" + href(newer) + "/photos/" + NamedValues.value(tagged.id()) + "/tile\"")))
                .andExpect(content().string(not(containsString(NamedValues.value(untagged.id()).toString()))))
                .andReturn().getResponse().getContentAsString();
        assertThat(html.indexOf(href(newer))).as("newest first on %s", url)
                .isLessThan(html.indexOf(href(older)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_anonymous_noJournalSection(String url, EntityName name) throws Exception {
        JOURNAL.add(sighting(ME, new EntityRef(new ArachnidsDomain(), name), Instant.now()));

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(HEADING))));
        assertThat(JOURNAL.reads()).as("a signed-out page reads no journal").isZero();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_otherNaturalistsSightings_neverShown(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new ArachnidsDomain(), name);
        Sighting theirs = sighting(SOMEONE_ELSE, rank, Instant.now());
        JOURNAL.add(theirs, photo(theirs, List.of(rank)));

        mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(HEADING)))
                .andExpect(content().string(not(containsString(NamedValues.value(theirs.id()).toString()))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_signedIn_pagesOnJournalPage(String url, EntityName name) throws Exception {
        EntityRef rank = new EntityRef(new ArachnidsDomain(), name);
        int pageSize = PageRequest.console(0).pageSize();
        for (int day = 0; day <= pageSize; day++) {
            JOURNAL.add(sighting(ME, rank, Instant.parse("2026-01-01T17:00:00Z").plus(Duration.ofDays(day))));
        }
        Sighting oldest = sighting(ME, rank, Instant.parse("2025-01-01T17:00:00Z"));
        JOURNAL.add(oldest);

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
        EntityRef rank = new EntityRef(new ArachnidsDomain(), name);
        Sighting mine = sighting(ME, rank, Instant.parse("2026-12-14T17:00:00Z"));
        JOURNAL.add(mine);

        mockMvc.perform(get(url).param("journalPage", String.valueOf(Integer.MAX_VALUE))
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(href(mine))));
    }

    private static Sighting sighting(NaturalistName observedBy, EntityRef subject, Instant observedOn) {
        return new Sighting(SightingId.create(), observedBy, List.of(new Participant(subject, null, null)), List.of(),
                observedOn, null, null, null, null, null);
    }

    private static SightingPhoto photo(Sighting of, List<EntityRef> shows) {
        return new SightingPhoto(SightingPhotoId.create(), of.id(), Instant.now(), FileName.of("photo.jpg"), shows);
    }

    private static String href(Sighting sighting) {
        return "/journal/sightings/" + NamedValues.value(sighting.id());
    }
}
