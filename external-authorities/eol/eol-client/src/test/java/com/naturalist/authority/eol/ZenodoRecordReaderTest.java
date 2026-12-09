package com.naturalist.authority.eol;

import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZenodoRecordReaderTest {

    private static final Observer observer = Observer.forClass(ZenodoRecordReaderTest.class);

    private static boolean valid(PublishedRelease release) {
        return observer.forMethod("valid").observable(release, "release").violations().isEmpty();
    }

    static String fixture(String name) {
        try (InputStream in = ZenodoRecordReaderTest.class.getResourceAsStream("/eol/" + name)) {
            assertThat(in).as(name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void read_versionsLatest18341714() {
        PublishedRelease release = ZenodoRecordReader.read(fixture("zenodo-versions-latest-18341714.json"));

        assertThat(release.zenodoRecord()).isEqualTo("18341714");
        assertThat(release.title()).isEqualTo("EOL Dynamic Hierarchy version 3.2");
        assertThat(release.version()).isEqualTo("3.2");
        assertThat(release.published()).isEqualTo(LocalDate.of(2026, 1, 22));
        assertThat(release.archiveName()).isEqualTo("eolDH32a.zip");
        assertThat(release.archiveMd5()).isEqualTo("e53a374ec9bfd8377923c4bbc4e92ac8");
        assertThat(release.archiveSize()).isEqualTo(200936409L);
        assertThat(valid(release)).isTrue();
    }

    @Test
    void read_variantTitle_isVersion31() {
        PublishedRelease release = ZenodoRecordReader.read(fixture("zenodo-record-17297786-variant.json"));

        assertThat(release.zenodoRecord()).isEqualTo("17297786");
        assertThat(release.title()).isEqualTo("EOL Dynamic Hierarchy version 3.1 with higher classification");
        assertThat(release.version()).isEqualTo("3.1");
        assertThat(valid(release)).isTrue();
    }

    @Test
    void read_testUpload_hasNoVersion() {
        PublishedRelease release = ZenodoRecordReader.read(fixture("zenodo-record-13239663-test.json"));

        assertThat(release.zenodoRecord()).isEqualTo("13239663");
        assertThat(release.title()).isEqualTo("EOL Dynamic Hierarchy: DH223test.zip");
        assertThat(release.version()).isNull();
        assertThat(valid(release)).isTrue();
    }

    @Test
    void read_bodyThatIsNotJson_throws() {
        assertThatThrownBy(() -> ZenodoRecordReader.read("<html>busy</html>"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void read_recordWithoutFiles_isAnInvalidRelease() {
        PublishedRelease release = ZenodoRecordReader.read(
                "{\"id\": 1, \"metadata\": {\"title\": \"EOL Dynamic Hierarchy version 3.2\", \"publication_date\": \"2026-01-22\"}}");

        assertThat(release.archiveName()).isNull();
        assertThat(valid(release)).isFalse();
    }
}
