package com.naturalist.insects;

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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** Who sees "Wrong organism?" under an insect page's photos, and the notice a moved photo leaves on its new page. */
@WebMvcTest
class InsectsImagesWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    /** The small milkweed bug's catalogue photo ({@code photos.json}), added by Patrick. */
    private static final String MILKWEED_BUG_PHOTO = "/photos/019b2a00-1002-7000-8000-000000001002";

    /** The address of the page that moves it, on the rank it is on now. */
    private static final String WRONG_ORGANISM =
            "href=\"/rank-photos/019b2a00-1002-7000-8000-000000001002"
                    + "/move?domain=insects&amp;rank=SPECIES&amp;name=lygaeus-kalmii\"";
    /** photos.json: a catalogue photo on no insect page. */
    private static final PhotoId UNSIGHTED = PhotoId.of(UUID.fromString("019b2a00-2003-7000-8000-000000002003"));
    /** photos.json: Patrick's own public photo, as his journal shares it to a rank page. */
    private static final PhotoId JOURNAL_PHOTO =
            PhotoId.of(UUID.fromString("019b2a00-0004-7000-8000-000000000004"));

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String ADMIN = "naturalistAdmin";
    private static final String LINK_TEXT = "Wrong organism?";

    @Autowired
    MockMvc mockMvc;

    /** Each rank page, one per rank, and the rank it shows. */
    static Stream<Arguments> rankPages() {
        return Stream.of(
                Arguments.of("/insects/orders/lepidoptera", InsectOrderName.of("lepidoptera")),
                Arguments.of("/insects/families/papilionidae", InsectFamilyName.of("papilionidae")),
                Arguments.of("/insects/genera/battus", InsectGenusName.of("battus")),
                Arguments.of("/insects/battus-philenor", InsectSpeciesName.of("battus-philenor")));
    }

    @Test
    void admin_seesWrongOrganismUnderACataloguePhoto() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/insects/lygaeus-kalmii").requestAttr(ADMIN, true))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(WRONG_ORGANISM)));
    }

    @Test
    void naturalistWhoAddedIt_seesIt() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/insects/lygaeus-kalmii")
                .requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(WRONG_ORGANISM)));
    }

    @Test
    void anotherNaturalist_doesNot() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/insects/lygaeus-kalmii")
                .requestAttr(CURRENT_NATURALIST, "delia-durrell"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString(MILKWEED_BUG_PHOTO + "/tile")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.not(Matchers.containsString(LINK_TEXT))));
    }

    /** A visitor may move nothing, so neither who added the photos nor who owns them is read. */
    @Test
    void visitor_doesNot() throws Exception {
        // loading the photos' fixture reads the observations they name
        database.getNamed(InsectImageTestEntitySource.class).entityStream();
        int readsOnLoading = database.getNamed(InsectObservationTestEntitySource.class).reads();

        mockMvc.perform(MockMvcRequestBuilders.get("/insects/lygaeus-kalmii"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString(MILKWEED_BUG_PHOTO + "/tile")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.not(Matchers.containsString(LINK_TEXT))));

        assertThat(database.getNamed(InsectObservationTestEntitySource.class).reads()).isEqualTo(readsOnLoading);
        assertThat(database.getNamed(PhotoTestEntitySource.class).reads()).isZero();
    }

    /** The photo is Patrick's own: he corrects the sighting it belongs to, and an admin does not move it either. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void journalPhoto_neverHasIt(String url, InsectRankName name) throws Exception {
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
    void everyRankPage_linksForAnAdminOnly_whenNobodyAddedThePhoto(String url, InsectRankName name) throws Exception {
        putOn(name, UNSIGHTED);
        String link = "href=\"/rank-photos/" + NamedValues.value(UNSIGHTED) + "/move?domain=insects&amp;rank="
                + name.rank().name() + "&amp;name=" + name.value() + "\"";

        mockMvc.perform(MockMvcRequestBuilders.get(url).requestAttr(ADMIN, true))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString(link)));
        mockMvc.perform(MockMvcRequestBuilders.get(url).requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString(link))));
    }

    /** The gallery names each photo's own rank, whatever page it is shown on. */
    @Test
    void photoOfALowerRank_linksWithItsOwnRank() {
        PhotoId photo = PhotoId.of(UUID.fromString("019b2a00-1002-7000-8000-000000001002"));
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("insects/observationGallery.jte", Map.of(
                "images", List.of(new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                        InsectImageId.create(), InsectSpeciesName.of("lygaeus-kalmii"),
                        Instant.parse("2026-12-25T10:00:00Z"), photo, null)),
                "alt", "Lygaeus, the genus page",
                "returnPath", "/insects/genera/lygaeus",
                "movable", Set.of(photo)), output);

        assertThat(output.toString()).contains(WRONG_ORGANISM);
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

        String view = InsectsControllerTestConfig.controller(failing)
                .detail(InsectSpeciesName.of("lygaeus-kalmii"), null, 0, request,
                        new MockHttpServletResponse(), model);
        ConsoleSliceTemplates.create().render(view + ".jte", model, output);

        assertThat(output.toString()).contains(MILKWEED_BUG_PHOTO + "/tile").doesNotContain(LINK_TEXT);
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
    private static void putOn(InsectRankName rank, PhotoId photo) {
        database.getNamed(InsectImageTestEntitySource.class).insert(new OrganismImage<>(
                InsectImageId.create(), rank, Instant.parse("2026-12-25T10:00:00Z"), photo, null));
    }
}
