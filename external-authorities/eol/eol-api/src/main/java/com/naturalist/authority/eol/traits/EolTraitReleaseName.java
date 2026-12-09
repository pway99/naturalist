package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

/** Natural key of an imported TraitBank release: {@code traits-} and the snapshot's ISO date, e.g. {@code traits-2026-06-26}. */
public final class EolTraitReleaseName extends EntityName {

    private static final Observer observer = Observer.forClass(EolTraitReleaseName.class);

    private EolTraitReleaseName(String value) {
        super(value);
    }

    public static EolTraitReleaseName of(String slug) {
        return new EolTraitReleaseName(slug);
    }

    /** The name of the release whose snapshot was taken on {@code snapshot}. */
    public static EolTraitReleaseName forSnapshot(@Nullable LocalDate snapshot) {
        observer.arguments("forSnapshot", i -> i
                .notNull(snapshot, "snapshot"))
                .throwWhenInvalid();
        return new EolTraitReleaseName("traits-" + snapshot);
    }

    @Override
    protected int maxLength() {
        return 24;
    }
}
