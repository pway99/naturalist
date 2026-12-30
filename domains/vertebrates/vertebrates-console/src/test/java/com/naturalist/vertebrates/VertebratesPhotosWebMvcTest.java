package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A rank page shows its own photos, and each card below it the photos of its rank and of every rank under that. */
@WebMvcTest
class VertebratesPhotosWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = VertebratesControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    static Stream<Arguments> rankPages() {
        return Stream.of(
                Arguments.of("/vertebrates/orders/squamata", VertebrateOrderName.of("squamata")),
                Arguments.of("/vertebrates/families/phrynosomatidae", VertebrateFamilyName.of("phrynosomatidae")),
                Arguments.of("/vertebrates/genera/sceloporus", VertebrateGenusName.of("sceloporus")),
                Arguments.of("/vertebrates/sceloporus-occidentalis", VertebrateSpeciesName.of("sceloporus-occidentalis")));
    }

    static Stream<String> pagesAboveTheSpecies() {
        return Stream.of("/vertebrates/orders/squamata", "/vertebrates/families/phrynosomatidae",
                "/vertebrates/genera/sceloporus");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_showsItsOwnPhoto(String url, VertebrateRankName rank) throws Exception {
        PhotoId photo = putOn(rank);

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"" + address(photo) + "\" data-photo-view")))
                .andExpect(content().string(containsString("src=\"" + address(photo) + "/tile\"")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rankPages")
    void rankPage_withoutPhotos_hasNoPhotoSection(String url, VertebrateRankName rank) throws Exception {
        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<h2>Photos</h2>"))))
                .andExpect(content().string(not(containsString("class=\"card-image-link\""))));
    }

    /** The photo is on the card, not among the page's own: it is of a lizard, not of every lizard and snake. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("pagesAboveTheSpecies")
    void aSpeciesPhoto_isOnTheCardAboveIt(String url) throws Exception {
        PhotoId photo = putOn(VertebrateSpeciesName.of("sceloporus-occidentalis"));

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("src=\"" + address(photo) + "/tile\"")))
                .andExpect(content().string(not(containsString("<h2>Photos</h2>"))));
    }

    @Test
    void aGenusPhoto_isNotOnItsSpeciesPage() throws Exception {
        PhotoId photo = putOn(VertebrateGenusName.of("sceloporus"));

        mockMvc.perform(get("/vertebrates/sceloporus-occidentalis"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(address(photo)))));
    }

    private static PhotoId putOn(VertebrateRankName rank) {
        PhotoId photo = PhotoId.create();
        database.getNamed(VertebrateImageTestEntitySource.class).insert(new OrganismImage<>(
                VertebrateImageId.create(), rank, Instant.parse("2026-12-25T10:00:00Z"), photo, null));
        return photo;
    }

    private static String address(PhotoId photo) {
        return "/photos/" + NamedValues.value(photo);
    }
}
