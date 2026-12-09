package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.time.Instant;
import java.util.function.Consumer;

/** Row of {@code eol_hierarchy.release}: one imported release of the hierarchy. */
@DboSchema(table = "release", primaryKey = "id", unique = {"name"}, entity = EolHierarchyRelease.class)
final class EolHierarchyReleaseDbo implements Dbo {
    Long id;                   // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String version;
    String zenodoRecord;
    String archiveMd5;
    Instant importedAt;
    Long taxonCount;
    Long synonymCount;

    private static final Observer observer = Observer.forClass(EolHierarchyReleaseDbo.class);

    static EolHierarchyReleaseDbo from(EolHierarchyRelease r) {
        observer.arguments("from", i -> i
                .namedEntity(r, "r"))
                .throwWhenInvalid();
        EolHierarchyReleaseDbo d = new EolHierarchyReleaseDbo();
        d.name = NamedValues.value(r.name());
        d.version = r.version();
        d.zenodoRecord = r.zenodoRecord();
        d.archiveMd5 = r.archiveMd5();
        d.importedAt = r.importedAt();
        d.taxonCount = r.taxonCount();
        d.synonymCount = r.synonymCount();
        return d;
    }

    EolHierarchyRelease toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EolHierarchyRelease(
                EolReleaseName.of(name), version, zenodoRecord, archiveMd5, importedAt, taxonCount, synonymCount);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 16, "name")
                .notBlank(version, "version")
                .notBlank(zenodoRecord, "zenodoRecord")
                .notBlank(archiveMd5, "archiveMd5")
                .maxLength(archiveMd5, 32, "archiveMd5")
                .notNull(importedAt, "importedAt")
                .atLeast(taxonCount, 0L, "taxonCount")
                .atLeast(synonymCount, 0L, "synonymCount");
    }
}
