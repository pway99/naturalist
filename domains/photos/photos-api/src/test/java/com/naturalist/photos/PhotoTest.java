package com.naturalist.photos;

import com.naturalist.data.FileName;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A photo is private to its owner until it is published; a public photo is seen by anyone, signed in or not. Only a
 * public catalogue photo may have no owner.
 */
class PhotoTest {

    private static final Observer observer = Observer.forClass(PhotoTest.class);
    private static final NaturalistName OWNER = NaturalistName.of("patrick-way");
    private static final NaturalistName OTHER = NaturalistName.of("delia-durrell");
    private static final Instant ADDED_ON = Instant.parse("2026-12-15T18:00:00Z");
    private static final FileName FILE = FileName.of("swallowtail.jpg");

    @Test
    void visibleTo_private_onlyItsOwner() {
        Photo photo = photo(OWNER, Visibility.PRIVATE);

        assertThat(photo.visibleTo(OWNER)).isTrue();
        assertThat(photo.visibleTo(OTHER)).isFalse();
        assertThat(photo.visibleTo(null)).as("anonymous").isFalse();
    }

    @Test
    void visibleTo_public_anyone() {
        Photo photo = photo(OWNER, Visibility.PUBLIC);

        assertThat(photo.visibleTo(OWNER)).isTrue();
        assertThat(photo.visibleTo(OTHER)).isTrue();
        assertThat(photo.visibleTo(null)).as("anonymous").isTrue();
        assertThat(photo(null, Visibility.PUBLIC).visibleTo(null)).as("an ownerless catalogue photo").isTrue();
    }

    @Test
    void visibleTo_aPrivatePhotoWithNoOwner_isSeenByNoOne() {
        assertThat(photo(null, Visibility.PRIVATE).visibleTo(OWNER)).isFalse();
        assertThat(photo(null, Visibility.PRIVATE).visibleTo(null)).isFalse();
    }

    @Test
    void published_isThePublicPhoto() {
        Photo photo = photo(OWNER, Visibility.PRIVATE);

        assertThat(photo.published()).isEqualTo(new Photo(photo.id(), OWNER, ADDED_ON, FILE, Visibility.PUBLIC));
    }

    @Test
    void invariants_aWellFormedPhoto_hasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("invariants_aWellFormedPhoto_hasNoViolations");

        assertThat(violations(methodObserver, photo(OWNER, Visibility.PRIVATE))).isEmpty();
        assertThat(violations(methodObserver, photo(OWNER, Visibility.PUBLIC))).isEmpty();
        assertThat(violations(methodObserver, photo(null, Visibility.PUBLIC))).isEmpty();
    }

    @Test
    void invariants_aPrivatePhoto_needsAnOwner() {
        MethodObserver methodObserver = observer.forMethod("invariants_aPrivatePhoto_needsAnOwner");

        assertThat(violations(methodObserver, photo(null, Visibility.PRIVATE)))
                .anyMatch(v -> v.contains("ownedOrPublic"));
    }

    @Test
    void invariants_requireIdAddedOnFileAndVisibility() {
        MethodObserver methodObserver = observer.forMethod("invariants_requireIdAddedOnFileAndVisibility");
        PhotoId id = PhotoId.create();

        assertThat(violations(methodObserver, new Photo(null, OWNER, ADDED_ON, FILE, Visibility.PRIVATE)))
                .anyMatch(v -> v.contains("id"));
        assertThat(violations(methodObserver, new Photo(id, OWNER, null, FILE, Visibility.PRIVATE)))
                .anyMatch(v -> v.contains("addedOn"));
        assertThat(violations(methodObserver, new Photo(id, OWNER, ADDED_ON, null, Visibility.PRIVATE)))
                .anyMatch(v -> v.contains("file"));
        assertThat(violations(methodObserver, new Photo(id, OWNER, ADDED_ON, FILE, null)))
                .anyMatch(v -> v.contains("visibility"));
    }

    private static Photo photo(NaturalistName owner, Visibility visibility) {
        return new Photo(PhotoId.create(), owner, ADDED_ON, FILE, visibility);
    }

    private static Set<String> violations(MethodObserver methodObserver, Photo photo) {
        return methodObserver.observable(photo, "photo")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
