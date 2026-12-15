package com.naturalist.insects;

import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.UncheckedIOException;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

    /** A small JPEG the store can decode. */
    private static final byte[] TINY_JPEG = ImageFixtures.decodableJpeg();

    /** An ISO-BMFF {@code ftypheic} header: a HEIC photo, which the store rejects. */
    private static final byte[] TINY_HEIC = {
            0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c',
            0, 0, 0, 0
    };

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
    void image_servesStoredUpload() throws Exception {
        FileName name = InsectsControllerTestConfig.IMAGE_STORE.store("insects", ImageUpload.of(TINY_JPEG));
        mockMvc.perform(get("/insects/images/" + NamedValues.value(name)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andExpect(content().bytes(TINY_JPEG));
    }

    @Test
    void image_missingIs404() throws Exception {
        mockMvc.perform(get("/insects/images/nope.jpg"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));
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
    void tile_missingIs404NoStore() throws Exception {
        mockMvc.perform(get("/insects/images/tile/nope.jpg"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    private static byte[] largeJpeg() {
        BufferedImage image = new BufferedImage(2000, 1500, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "jpg", encoded);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return encoded.toByteArray();
    }

    @Test
    void tile_servesTheStoredTile() throws Exception {
        FileName name = InsectsControllerTestConfig.IMAGE_STORE.store("insects", ImageUpload.of(largeJpeg()));
        byte[] body = mockMvc.perform(get("/insects/images/tile/" + NamedValues.value(name)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage tile = ImageIO.read(new ByteArrayInputStream(body));
        assertThat(tile.getWidth()).isEqualTo(640);
        assertThat(tile.getHeight()).isEqualTo(480);
    }

    @Test
    void rankPage_showsTilesNotPhotos() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("src=\"/insects/images/tile/pipevine-swallow-tail.jpg\"")))
                .andExpect(content().string(containsString("/images/photo-not-found.svg")))
                .andExpect(content().string(not(containsString("src=\"/insects/images/pipevine-swallow-tail.jpg\""))));
    }

    @Test
    void gallery_linksEachTileToItsPhoto() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-photo-view")))
                .andExpect(content().string(containsString("href=\"/insects/images/pipevine-swallow-tail.jpg\"")));
    }

    @Test
    void listing_cardsShowTilesLinkedToTheRankPage() throws Exception {
        mockMvc.perform(get("/insects/species").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("src=\"/insects/images/tile/pipevine-swallow-tail.jpg\"")))
                .andExpect(content().string(containsString("/images/photo-not-found.svg")))
                .andExpect(content().string(containsString("href=\"/insects/battus-philenor\" class=\"card-image-link\"")))
                .andExpect(content().string(not(containsString("src=\"/insects/images/pipevine-swallow-tail.jpg\""))));
    }
}
