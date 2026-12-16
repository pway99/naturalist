package com.naturalist.photos.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.TestPhotosIdentifiers;
import com.naturalist.photos.Visibility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * {@code /photos/{id}} and its tile as a DB-free, scan-free, security-free {@code @WebMvcTest} slice
 * ({@link PhotosControllerTestConfig}). A viewer is signed in through the {@code naturalist.currentNaturalistName}
 * request attribute; without it the request is anonymous. A private photo is its owner's alone: anyone else, signed in
 * or not, gets the same uncached 404 as a photo that does not exist, never a 403, so its existence is not revealed.
 */
@WebMvcTest
class PhotosControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = PhotosControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final NaturalistName PATRICK = NaturalistName.of("patrick-way");
    private static final String DELIA = "delia-durrell";

    @Autowired
    MockMvc mockMvc;

    private static PhotoId storedId(Visibility visibility) {
        return PhotosControllerTestConfig.PHOTOS.photoCommand()
                .store(PATRICK, ImageUpload.of(ImageFixtures.decodableJpeg()), visibility);
    }

    private static String stored(Visibility visibility) {
        return path(storedId(visibility));
    }

    private static String path(PhotoId id) {
        return "/photos/" + NamedValues.value(id);
    }

    private MockHttpServletResponse fetch(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    @Test
    void photo_private_ownerSeesIt() throws Exception {
        String photo = stored(Visibility.PRIVATE);

        MockHttpServletResponse full = fetch(get(photo).requestAttr(CURRENT_NATURALIST, "patrick-way"));

        assertThat(full.getStatus()).isEqualTo(200);
        assertThat(full.getContentType()).isEqualTo("image/jpeg");
        assertThat(full.getContentAsByteArray()).isNotEmpty();
        assertThat(full.getHeader("Cache-Control")).contains("private").contains("no-cache");
    }

    @Test
    void photo_private_otherNaturalist404() throws Exception {
        String photo = stored(Visibility.PRIVATE);

        MockHttpServletResponse response = fetch(get(photo).requestAttr(CURRENT_NATURALIST, DELIA));

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getHeader("Cache-Control")).contains("no-store");
        assertThat(response.getContentAsByteArray()).isEmpty();
        assertThat(database.counts().violations("PhotosController.serve.visibleToViewer")).hasSize(1);
    }

    @Test
    void photo_private_anonymous404() throws Exception {
        String photo = stored(Visibility.PRIVATE);

        MockHttpServletResponse response = fetch(get(photo));

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentAsByteArray()).isEmpty();
    }

    @Test
    void photo_public_anyoneSeesIt() throws Exception {
        String photo = stored(Visibility.PUBLIC);

        MockHttpServletResponse anonymous = fetch(get(photo));
        MockHttpServletResponse delia = fetch(get(photo).requestAttr(CURRENT_NATURALIST, DELIA));
        MockHttpServletResponse owner = fetch(get(photo).requestAttr(CURRENT_NATURALIST, "patrick-way"));

        assertThat(anonymous.getStatus()).isEqualTo(200);
        assertThat(anonymous.getContentType()).isEqualTo("image/jpeg");
        assertThat(anonymous.getHeader("Cache-Control")).contains("public");
        assertThat(delia.getStatus()).isEqualTo(200);
        assertThat(owner.getStatus()).isEqualTo(200);
    }

    @Test
    void photo_publicWithAnOwner_isRevalidatedEveryTime_sinceItCanBeMadePrivateAgain() throws Exception {
        String photo = stored(Visibility.PUBLIC);

        String full = fetch(get(photo)).getHeader("Cache-Control");
        String tile = fetch(get(photo + "/tile")).getHeader("Cache-Control");

        assertThat(full).contains("public").contains("no-cache").doesNotContain("max-age");
        assertThat(tile).contains("public").contains("no-cache").doesNotContain("max-age");
    }

    @Test
    void photo_ownerlessCataloguePhoto_isCachedPubliclyForAYear_immutable() throws Exception {
        String photo = path(PhotosControllerTestConfig.PHOTOS.photoCommand()
                .store(null, ImageUpload.of(ImageFixtures.decodableJpeg()), Visibility.PUBLIC));

        String full = fetch(get(photo)).getHeader("Cache-Control");
        String tile = fetch(get(photo + "/tile")).getHeader("Cache-Control");

        assertThat(full).contains("public").contains("max-age=31536000").contains("immutable").doesNotContain("no-cache");
        assertThat(tile).contains("public").contains("max-age=31536000").contains("immutable").doesNotContain("no-cache");
    }

    @Test
    void photo_madePrivateAgain_is404ToOthers_andNotCachedForThem() throws Exception {
        PhotoId id = storedId(Visibility.PUBLIC);
        assertThat(fetch(get(path(id))).getStatus()).isEqualTo(200);

        PhotosControllerTestConfig.PHOTOS.photoCommand().setVisibility(Set.of(id), Visibility.PRIVATE);

        MockHttpServletResponse anonymous = fetch(get(path(id)));
        assertThat(anonymous.getStatus()).isEqualTo(404);
        assertThat(anonymous.getHeader("Cache-Control")).contains("no-store");
    }

    @Test
    void photo_published_isThenSeenByAnyone() throws Exception {
        PhotoId id = storedId(Visibility.PRIVATE);
        String photo = path(id);
        assertThat(fetch(get(photo)).getStatus()).isEqualTo(404);

        PhotosControllerTestConfig.PHOTOS.photoCommand().publish(id);

        assertThat(fetch(get(photo)).getStatus()).isEqualTo(200);
    }

    @Test
    void tile_private_ownerSeesIt_othersAndAnonymous404() throws Exception {
        String tile = stored(Visibility.PRIVATE) + "/tile";

        MockHttpServletResponse owner = fetch(get(tile).requestAttr(CURRENT_NATURALIST, "patrick-way"));
        MockHttpServletResponse delia = fetch(get(tile).requestAttr(CURRENT_NATURALIST, DELIA));
        MockHttpServletResponse anonymous = fetch(get(tile));

        assertThat(owner.getStatus()).isEqualTo(200);
        assertThat(owner.getContentType()).isEqualTo("image/jpeg");
        assertThat(owner.getHeader("Cache-Control")).contains("private");
        assertThat(delia.getStatus()).isEqualTo(404);
        assertThat(anonymous.getStatus()).isEqualTo(404);
    }

    @Test
    void tile_public_anyoneSeesIt() throws Exception {
        String tile = stored(Visibility.PUBLIC) + "/tile";

        assertThat(fetch(get(tile)).getStatus()).isEqualTo(200);
        assertThat(fetch(get(tile).requestAttr(CURRENT_NATURALIST, DELIA)).getStatus()).isEqualTo(200);
    }

    /** A missing photo and someone else's private photo are the same answer: nothing tells them apart. */
    @Test
    void photo_missing_isTheSame404_asAnotherNaturalistsPrivatePhoto() throws Exception {
        String missing = path(TestPhotosIdentifiers.Photo.NotFound.id);
        MockHttpServletResponse notThere = fetch(get(missing).requestAttr(CURRENT_NATURALIST, DELIA));
        MockHttpServletResponse notHers = fetch(get(stored(Visibility.PRIVATE)).requestAttr(CURRENT_NATURALIST, DELIA));

        assertThat(notThere.getStatus()).isEqualTo(404).isEqualTo(notHers.getStatus());
        assertThat(notThere.getHeader("Cache-Control")).isEqualTo(notHers.getHeader("Cache-Control"));
        assertThat(notThere.getContentAsByteArray()).isEqualTo(notHers.getContentAsByteArray());
    }

    @Test
    void photo_malformedId_is404() throws Exception {
        assertThat(fetch(get("/photos/not-an-id")).getStatus()).isEqualTo(404);
        assertThat(fetch(get("/photos/not-an-id/tile")).getStatus()).isEqualTo(404);
    }

    /** A row whose file is not in the store (the fixture names files no store holds) is a 404, never a 500. */
    @Test
    void photo_whoseFileIsGone_is404() throws Exception {
        String publicRowWithNoFile = path(TestPhotosIdentifiers.Photo.CataloguePipevine.id);

        assertThat(fetch(get(publicRowWithNoFile)).getStatus()).isEqualTo(404);
    }
}
