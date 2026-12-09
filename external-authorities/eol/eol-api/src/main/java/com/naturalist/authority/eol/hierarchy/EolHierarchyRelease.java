package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** One imported release of the hierarchy: which version, from which archive, when, and how much it held. */
public record EolHierarchyRelease(
        EolReleaseName name,
        String version,
        String zenodoRecord,
        String archiveMd5,
        Instant importedAt,
        Long taxonCount,
        Long synonymCount
) implements NamedEntity<EolReleaseName> {

    private static final Pattern MD5 = Pattern.compile("[0-9a-fA-F]{32}");

    /** True when the name is the one {@link EolReleaseName#forVersion} gives this version; false for a blank version. */
    boolean nameMatchesVersion() {
        return name != null && version != null && !version.isBlank()
                && NamedValues.value(name).equals("dh-" + version.replace('.', '-').toLowerCase(Locale.ROOT));
    }

    /** True when the archive checksum is 32 hexadecimal characters. */
    boolean hasMd5Archive() {
        return archiveMd5 != null && MD5.matcher(archiveMd5).matches();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .isTrue(DhVersions.isVersion(version), "version")
                .isTrue(nameMatchesVersion(), "nameMatchesVersion")
                .isTrue(PublishedRelease.isRecordId(zenodoRecord), "zenodoRecord")
                .isTrue(hasMd5Archive(), "archiveMd5")
                .notNull(importedAt, "importedAt")
                .atLeast(taxonCount, 0L, "taxonCount")
                .atLeast(synonymCount, 0L, "synonymCount");
    }
}
