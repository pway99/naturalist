package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Catalog render + add-photo behavior for {@link InsectsController}: the species
 * listing renders its heading, the detail page renders the add-photo form and the
 * life-stages section, and posting a photo redirects back to the species. A
 * DB-free, scan-free, security-free {@code @WebMvcTest} slice
 * ({@link InsectsControllerTestConfig}). The CSRF hidden field is driven by the
 * {@code naturalistCsrfParam}/{@code naturalistCsrfToken} request attributes the
 * app's {@code NaturalistHeaderInterceptor} publishes in production, set directly
 * here. Security-filter behavior (login redirects, CSRF enforcement) is asserted
 * app-side in {@code console.auth.InsectsRouteSecurityWebMvcTest}.
 */
@WebMvcTest
class InsectsCatalogWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    /** The pipevine swallowtail's catalogue photo in the photo store ({@code photos.json}, ownerless and public). */
    private static final String PIPEVINE_PHOTO = "/photos/019b2a00-0003-7000-8000-000000000003";

    @Autowired
    MockMvc mockMvc;

    @Test
    void listing_rendersCatalogHeading() throws Exception {
        mockMvc.perform(get("/insects/species").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(containsString("Insect Species")))
                .andExpect(content().string(containsString("species documented in the garden")));
    }

    @Test
    void detail_rendersLifeStagesCollapsible() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-storage-key=\"life-stages\"")))
                .andExpect(content().string(containsString("data-storage-key=\"life-stage-egg\"")))
                .andExpect(content().string(containsString("<h2>Life Stages</h2>")));
    }

    @Test
    void detail_doesNotRenderStandalonePlateLink() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("View Life Stages"))));
    }

    @Test
    void unknownGuild_answersNotFound_namingAGuild() throws Exception {
        mockMvc.perform(get("/insects/guild/xx-not-a-guild"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("No guild named <code>xx-not-a-guild</code>")))
                .andExpect(content().string(containsString("href=\"/insects/orders\"")));
    }

    @Test
    void unknownClade_answersNotFound_namingAClade() throws Exception {
        mockMvc.perform(get("/insects/clades/xx-not-a-clade"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("No clade named <code>xx-not-a-clade</code>")));
    }

    @Test
    void unknownSpecies_answersNotFound_namingAnInsect() throws Exception {
        mockMvc.perform(get("/insects/xx-not-an-insect"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("No insect named <code>xx-not-an-insect</code>")));
    }

    @Test
    void updateNotes_byNonOwner_redirectsNotSaved_withoutChange() throws Exception {
        InsectObservationId id = InsectsControllerTestConfig.observed(InsectSpeciesName.of("battus-philenor"),
                NaturalistName.of("pat-way"), "original");

        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "overwritten")
                .requestAttr(CURRENT_NATURALIST, "mallory"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=notes-not-saved"));

        assertThat(InsectsControllerTestConfig.INSECTS.insectQuery().observations().getByName(id)
                .orElseThrow().notes()).isEqualTo("original");

        assertThat(database.counts().violations("InsectsController.updateNotes.notesSaved")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void updateNotes_unknownId_redirectsNotSaved() throws Exception {
        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(InsectObservationId.create()).toString())
                .param("notes", "overwritten")
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=notes-not-saved"));
    }

    @Test
    void updateNotes_notSaved_fromFamilyPage_keepsTheQueryString() throws Exception {
        mockMvc.perform(post("/insects/papilionidae/notes")
                .param("observationId", NamedValues.value(InsectObservationId.create()).toString())
                .param("notes", "overwritten")
                .param("returnPath", "/insects/families/papilionidae?lens=on")
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/families/papilionidae?lens=on&error=notes-not-saved"));
    }

    @Test
    void detail_rendersNotesNotSaved_withNoReason() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor?error=notes-not-saved")
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your notes were not saved.")))
                .andExpect(content().string(not(containsString("observedByViewer"))))
                .andExpect(content().string(not(containsString("observationFound"))));
    }

    @Test
    void updateNotes_byOwner_changesNotes() throws Exception {
        InsectObservationId id = InsectsControllerTestConfig.observed(InsectSpeciesName.of("battus-philenor"),
                NaturalistName.of("pat-way"), "original");

        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "revised")
                .requestAttr(CURRENT_NATURALIST, "pat-way"))
                .andExpect(status().is3xxRedirection());

        assertThat(InsectsControllerTestConfig.INSECTS.insectQuery().observations().getByName(id)
                .orElseThrow().notes()).isEqualTo("revised");
    }

    @Test
    void rankPage_showsTilesNotPhotos() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("src=\"" + PIPEVINE_PHOTO + "/tile\"")))
                .andExpect(content().string(containsString("/images/photo-not-found.svg")))
                .andExpect(content().string(not(containsString("src=\"" + PIPEVINE_PHOTO + "\""))));
    }

    @Test
    void gallery_linksEachTileToItsPhoto() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-photo-view")))
                .andExpect(content().string(containsString("href=\"" + PIPEVINE_PHOTO + "\"")));
    }

    @Test
    void listing_cardsShowTilesLinkedToTheRankPage() throws Exception {
        mockMvc.perform(get("/insects/species").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("src=\"" + PIPEVINE_PHOTO + "/tile\"")))
                .andExpect(content().string(containsString("/images/photo-not-found.svg")))
                .andExpect(content().string(containsString("href=\"/insects/battus-philenor\" class=\"card-image-link\"")))
                .andExpect(content().string(not(containsString("src=\"" + PIPEVINE_PHOTO + "\""))));
    }

    @Test
    void speciesPage_imagesServedFromPhotos() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"" + PIPEVINE_PHOTO + "\" data-photo-view")))
                .andExpect(content().string(containsString("src=\"" + PIPEVINE_PHOTO + "/tile\"")))
                .andExpect(content().string(not(containsString("/insects/images/"))));
    }

    @Test
    void oldImageRoutes_areGone() throws Exception {
        mockMvc.perform(get("/insects/images/pipevine-swallow-tail.jpg"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/insects/images/tile/pipevine-swallow-tail.jpg"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rankPage_anErrorItDoesNotHave_isCountedAndShowsNone() throws Exception {
        mockMvc.perform(get("/insects/families/papilionidae").param("error", "made-up"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/insects/species").param("error", "made-up"))
                .andExpect(status().isOk());

        assertThat(database.counts().violations("InsectsController.familyDetail.error")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.list.error")).hasSize(1);
    }
}
