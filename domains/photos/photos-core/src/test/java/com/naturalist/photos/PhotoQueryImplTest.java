package com.naturalist.photos;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhotoQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PhotoQuery query;

    @Test
    void byId_known_returnsThePhoto_whateverItsVisibility() {
        assertThat(query.byId(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id))
                .hasValueSatisfying(photo -> assertThat(photo.visibility()).isEqualTo(Visibility.PRIVATE));
        assertThat(query.byId(TestPhotosIdentifiers.Photo.CataloguePipevine.id))
                .hasValueSatisfying(photo -> assertThat(photo.owner()).isNull());
    }

    @Test
    void byId_unknown_isEmpty() {
        assertThat(query.byId(TestPhotosIdentifiers.Photo.NotFound.id)).isEmpty();
    }

    @Test
    void byId_null_isRefusedAndCounted() {
        assertThatThrownBy(() -> query.byId(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("id");
        assertThat(nte.counts().violationsUnder("PhotoQueryImpl.byId")).hasSize(1);
    }

    @Test
    void byIds_returnsTheKnownOnes_inOneRead() {
        assertThat(query.byIds(Set.of(
                TestPhotosIdentifiers.Photo.PatricksSwallowtail.id,
                TestPhotosIdentifiers.Photo.DeliasPond.id,
                TestPhotosIdentifiers.Photo.NotFound.id)).stream())
                .extracting(Photo::id)
                .containsExactlyInAnyOrder(
                        TestPhotosIdentifiers.Photo.PatricksSwallowtail.id,
                        TestPhotosIdentifiers.Photo.DeliasPond.id);
    }

    @Test
    void byIds_empty_isEmpty() {
        assertThat(query.byIds(Set.of()).stream()).isEmpty();
    }

    @Test
    void byIds_null_isRefusedAndCounted() {
        assertThatThrownBy(() -> query.byIds(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("ids");
        assertThat(nte.counts().violationsUnder("PhotoQueryImpl.byIds")).hasSize(1);
    }
}
