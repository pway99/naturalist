package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.identification.RankPhotoQuery;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoTestEntitySource;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import com.naturalist.test.observability.ObserverCount;
import gg.jte.output.StringOutput;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.ui.ExtendedModelMap;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * An arachnid page's photos are served from the one photo store: each tile links {@code /photos/{id}/tile} and opens
 * {@code /photos/{id}}, built from the image's {@code PhotoId} alone. The arachnids console serves no image of its own.
 */
@WebMvcTest
class ArachnidsImagesWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    /** The crab spider's catalogue photo in the photo store ({@code photos.json}, ownerless and public). */
    private static final String CRAB_SPIDER_PHOTO = "/photos/019b2a00-3001-7000-8000-000000003001";

    /** The address of the page that moves it, on the rank it is on now. */
    private static final String WRONG_ORGANISM =
            "href=\"/rank-photos/019b2a00-3001-7000-8000-000000003001"
                    + "/move?domain=arachnids&amp;rank=SPECIES&amp;name=misumessus-oblongus\"";
    /** photos.json: a catalogue photo on none of the pages tested here. */
    private static final PhotoId UNSIGHTED = PhotoId.of(UUID.fromString("019b2a00-0003-7000-8000-000000000003"));
    /** photos.json: Patrick's own public photo, as his journal shares it to a rank page. */
    private static final PhotoId JOURNAL_PHOTO =
            PhotoId.of(UUID.fromString("019b2a00-0004-7000-8000-000000000004"));

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String ADMIN = "naturalistAdmin";
    private static final String LINK_TEXT = "Wrong organism?";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_imagesServedFromPhotos() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("src=\"" + CRAB_SPIDER_PHOTO + "/tile\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"" + CRAB_SPIDER_PHOTO + "\" data-photo-view")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString("/arachnids/images/"))));
    }

    @Test
    void oldImageRoutes_areGone() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/tile/019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    /** Each rank page, one per rank, and the rank it shows. */
    static Stream<Arguments> rankPages() {
        return Stream.of(
                Arguments.of("/arachnids/orders/araneae", ArachnidOrderName.of("araneae")),
                Arguments.of("/arachnids/families/thomisidae", ArachnidFamilyName.of("thomisidae")),
                Arguments.of("/arachnids/genera/misumessus", ArachnidGenusName.of("misumessus")),
                Arguments.of("/arachnids/misumessus-oblongus", ArachnidSpeciesName.of("misumessus-oblongus")));
    }

    @Test
    void admin_seesWrongOrganismUnderACataloguePhoto() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus").requestAttr(ADMIN, true))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(WRONG_ORGANISM)));
    }

    @Test
    void naturalistWhoAddedIt_seesIt() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus")
                .requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(WRONG_ORGANISM)));
    }

    @Test
    void anotherNaturalist_doesNot() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus")
                .requestAttr(CURRENT_NATURALIST, "delia-durrell"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString(CRAB_SPIDER_PHOTO + "/tile")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.not(Matchers.containsString(LINK_TEXT))));
    }

    /** A visitor may move nothing, so neither who added the photos nor who owns them is read. */
    @Test
    void visitor_doesNot() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString(CRAB_SPIDER_PHOTO + "/tile")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.not(Matchers.containsString(LINK_TEXT))));

        assertThat(database.getNamed(ArachnidObservationTestEntitySource.class).reads()).isZero();
        assertThat(database.getNamed(PhotoTestEntitySource.class).reads()).isZero();
    }

    /** The photo is Patrick's own: he corrects the sighting it belongs to, and an admin does not move it either. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void journalPhoto_neverHasIt(String url, ArachnidRankName name) throws Exception {
        putOn(name, JOURNAL_PHOTO);

        mockMvc.perform(MockMvcRequestBuilders.get(url)
                .requestAttr(ADMIN, true)
                .requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(
                        "href=\"/photos/" + NamedValues.value(JOURNAL_PHOTO) + "\" data-photo-view")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString(
                        "/rank-photos/" + NamedValues.value(JOURNAL_PHOTO)))));
    }

    /** The catalogue photo here has no observation, so no naturalist added it and only an admin may move it. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void everyRankPage_linksForAnAdminOnly_whenNobodyAddedThePhoto(String url, ArachnidRankName name) throws Exception {
        putOn(name, UNSIGHTED);
        String link = "href=\"/rank-photos/" + NamedValues.value(UNSIGHTED) + "/move?domain=arachnids&amp;rank="
                + name.rank().name() + "&amp;name=" + name.value() + "\"";

        mockMvc.perform(MockMvcRequestBuilders.get(url).requestAttr(ADMIN, true))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(link)));
        mockMvc.perform(MockMvcRequestBuilders.get(url).requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString(link))));
    }

    /** Moving a photo is an extra: when nobody can say who may, the page shows without the links. */
    @Test
    void movableFails_pageStillShows() {
        RankPhotoQuery failing = (RankPhotoQuery) Proxy.newProxyInstance(RankPhotoQuery.class.getClassLoader(),
                new Class<?>[]{RankPhotoQuery.class}, (proxy, method, args) -> {
                    throw new IllegalStateException("the photo store cannot be read");
                });
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(ADMIN, true);
        ExtendedModelMap model = new ExtendedModelMap();
        StringOutput output = new StringOutput();

        String view = ArachnidsControllerTestConfig.controller(failing)
                .speciesDetail(ArachnidSpeciesName.of("misumessus-oblongus"), 0, request,
                        new MockHttpServletResponse(), model);
        ConsoleSliceTemplates.create().render(view + ".jte", model, output);

        assertThat(output.toString()).contains(CRAB_SPIDER_PHOTO + "/tile").doesNotContain(LINK_TEXT);
        assertThat(database.counts().all())
                .filteredOn(count -> "swallowed".equals(count.handling()))
                .extracting(ObserverCount::name, ObserverCount::level)
                .containsExactly(tuple("MovableRankPhotos.among.movablePhotosRead", "error"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void photoNotice_isShown(String url) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get(url).flashAttr("photoNotice", "Photo moved from Battus philenor."))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(
                        "role=\"status\">Photo moved from Battus philenor.</p>")));
        mockMvc.perform(MockMvcRequestBuilders.get(url))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.not(Matchers.containsString("photo-notice"))));
    }

    /** Puts {@code photo} on {@code rank}, with no observation. */
    private static void putOn(ArachnidRankName rank, PhotoId photo) {
        database.getNamed(ArachnidImageTestEntitySource.class).insert(new OrganismImage<>(
                ArachnidImageId.create(), rank, Instant.parse("2026-12-25T10:00:00Z"), photo, null));
    }
}
