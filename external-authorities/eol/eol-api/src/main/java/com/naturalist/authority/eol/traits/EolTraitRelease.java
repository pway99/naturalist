package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * One imported TraitBank release: which snapshot, from which Zenodo archive, under which licence (EOL's, for the
 * compilation), when, and how much it held.
 */
public record EolTraitRelease(
        EolTraitReleaseName name,
        LocalDate snapshot,
        String zenodoRecord,
        String archiveMd5,
        @Nullable EolLicence licence,
        Instant importedAt,
        Long traitCount,
        Long metadataCount,
        Long inferredCount,
        Long resourceCount
) implements NamedEntity<EolTraitReleaseName> {

    private static final Pattern MD5 = Pattern.compile("[0-9a-fA-F]{32}");

    /** True when the name is the one {@link EolTraitReleaseName#forSnapshot} gives the snapshot. */
    boolean nameMatchesSnapshot() {
        return name != null && snapshot != null && name.equals(EolTraitReleaseName.forSnapshot(snapshot));
    }

    /** True when the archive checksum is 32 hexadecimal characters. */
    boolean hasMd5Archive() {
        return archiveMd5 != null && MD5.matcher(archiveMd5).matches();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .notNull(snapshot, "snapshot")
                .isTrue(nameMatchesSnapshot(), "nameMatchesSnapshot")
                .isTrue(PublishedRelease.isRecordId(zenodoRecord), "zenodoRecord")
                .isTrue(hasMd5Archive(), "archiveMd5")
                .namedValueOrNull(licence, "licence")
                .notNull(importedAt, "importedAt")
                .atLeast(traitCount, 0L, "traitCount")
                .atLeast(metadataCount, 0L, "metadataCount")
                .atLeast(inferredCount, 0L, "inferredCount")
                .atLeast(resourceCount, 0L, "resourceCount");
    }
}
