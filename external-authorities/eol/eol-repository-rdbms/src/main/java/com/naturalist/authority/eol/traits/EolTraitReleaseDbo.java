package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.function.Consumer;

/** Row of {@code eol_traits.release}: one imported TraitBank release. */
@DboSchema(table = "release", primaryKey = "id", unique = {"name"}, entity = EolTraitRelease.class)
final class EolTraitReleaseDbo implements Dbo {
    Long id;                   // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    LocalDate snapshot;
    String zenodoRecord;
    String archiveMd5;
    String licence;
    Instant importedAt;
    Long traitCount;
    Long metadataCount;
    Long inferredCount;
    Long resourceCount;

    private static final Observer observer = Observer.forClass(EolTraitReleaseDbo.class);

    static EolTraitReleaseDbo from(EolTraitRelease r) {
        observer.arguments("from", i -> i
                .namedEntity(r, "r"))
                .throwWhenInvalid();
        EolTraitReleaseDbo d = new EolTraitReleaseDbo();
        d.name = NamedValues.value(r.name());
        d.snapshot = r.snapshot();
        d.zenodoRecord = r.zenodoRecord();
        d.archiveMd5 = r.archiveMd5();
        d.licence = NamedValues.value(r.licence());
        d.importedAt = r.importedAt();
        d.traitCount = r.traitCount();
        d.metadataCount = r.metadataCount();
        d.inferredCount = r.inferredCount();
        d.resourceCount = r.resourceCount();
        return d;
    }

    EolTraitRelease toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EolTraitRelease(
                EolTraitReleaseName.of(name), snapshot, zenodoRecord, archiveMd5,
                licence == null ? null : EolLicence.of(licence), importedAt, traitCount, metadataCount,
                inferredCount, resourceCount);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 24, "name")
                .notNull(snapshot, "snapshot")
                .notBlank(zenodoRecord, "zenodoRecord")
                .maxLength(zenodoRecord, 16, "zenodoRecord")
                .notBlank(archiveMd5, "archiveMd5")
                .maxLength(archiveMd5, 32, "archiveMd5")
                .maxLength(licence, EolLicence.MAX_LENGTH, "licence")
                .notNull(importedAt, "importedAt")
                .atLeast(traitCount, 0L, "traitCount")
                .atLeast(metadataCount, 0L, "metadataCount")
                .atLeast(inferredCount, 0L, "inferredCount")
                .atLeast(resourceCount, 0L, "resourceCount");
    }
}
