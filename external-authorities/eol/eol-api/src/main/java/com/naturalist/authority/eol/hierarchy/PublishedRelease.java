package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * One DH upload as Zenodo publishes it: its record id, title, the version read out of the title (null when the
 * title names none), publication date, and its archive's name, md5 and size in bytes.
 */
public record PublishedRelease(
        String zenodoRecord,
        String title,
        @Nullable String version,
        LocalDate published,
        String archiveName,
        String archiveMd5,
        Long archiveSize
) implements ValueObject {

    private static final Pattern RECORD_ID = Pattern.compile("[1-9][0-9]{0,17}");
    private static final Pattern MD5 = Pattern.compile("[0-9a-fA-F]{32}");

    /** A release whose version is read out of {@code title}. */
    public static PublishedRelease of(String zenodoRecord, String title, LocalDate published,
                                      String archiveName, String archiveMd5, Long archiveSize) {
        return new PublishedRelease(zenodoRecord, title, DhVersions.versionIn(title), published,
                archiveName, archiveMd5, archiveSize);
    }

    /** True when {@code value} is a Zenodo record id: digits only, never a path. */
    public static boolean isRecordId(@Nullable String value) {
        return value != null && RECORD_ID.matcher(value).matches();
    }

    /** True when the version is the one the title names (both null when it names none). */
    boolean versionMatchesTitle() {
        return Objects.equals(version, DhVersions.versionIn(title));
    }

    /** True when the archive checksum is 32 hexadecimal characters. */
    boolean hasMd5Archive() {
        return archiveMd5 != null && MD5.matcher(archiveMd5).matches();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .isTrue(isRecordId(zenodoRecord), "zenodoRecord")
                .notBlank(title, "title")
                .isTrue(versionMatchesTitle(), "versionMatchesTitle")
                .notNull(published, "published")
                .notBlank(archiveName, "archiveName")
                .isTrue(hasMd5Archive(), "archiveMd5")
                .atLeast(archiveSize, 0L, "archiveSize");
    }
}
