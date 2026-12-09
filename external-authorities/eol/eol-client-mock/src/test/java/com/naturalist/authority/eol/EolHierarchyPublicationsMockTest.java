package com.naturalist.authority.eol;

import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolHierarchyPublicationsMockTest {

    private final EolHierarchyPublicationsMock publications = new EolHierarchyPublicationsMock();

    @Test
    void latest_answersDh32ForAnyRecord() {
        PublishedRelease release = publications.latest("13239662");

        assertThat(release.zenodoRecord()).isEqualTo("18341714");
        assertThat(release.version()).isEqualTo("3.2");
        assertThat(release.published()).isEqualTo(LocalDate.of(2026, 1, 22));
        assertThat(release.archiveName()).isEqualTo("eolDH32a.zip");
        assertThat(release.archiveMd5()).isEqualTo("e53a374ec9bfd8377923c4bbc4e92ac8");
        assertThat(release.archiveSize()).isEqualTo(200936409L);
    }

    @Test
    void latest_recordThatIsNotAnId_isRefused() {
        assertThatThrownBy(() -> publications.latest("../admin"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("zenodoRecord");
    }
}
