package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * The last answer of the release watch: the live release, the newest one Zenodo publishes, the verdict on the two,
 * when the watch last checked and when a check last succeeded. A failed check keeps the last good {@code published}
 * and {@code lastSuccessAt}, so a run of failures shows as a stale {@code lastSuccessAt}.
 */
public record EolReleaseStatus(
        @Nullable EolHierarchyRelease live,
        @Nullable PublishedRelease published,
        Verdict verdict,
        Instant checkedAt,
        @Nullable Instant lastSuccessAt
) implements ReadModel {

    /** How the newest published release compares with the live one. */
    public enum Verdict {
        /** The live release is the newest upload. */
        CURRENT,
        /** Another upload of the same version, or a lower one: a re-upload or a variant, worth a look. */
        NEW_UPLOAD,
        /** A higher version: import it. */
        NEWER_VERSION,
        /** No release is live yet. */
        NOT_IMPORTED,
        /** The check failed, has not run, or the newest title names no version. */
        UNKNOWN
    }

    /**
     * The status before the first check: verdict {@code UNKNOWN}, nothing known. Never throws (C1); a null
     * {@code now} gives a status whose own {@code invariants()} fail on {@code checkedAt}.
     */
    public static EolReleaseStatus notYetChecked(Instant now) {
        return new EolReleaseStatus(null, null, Verdict.UNKNOWN, now, null);
    }

    /** True when a verdict that compares the two releases has both of them, and {@code NOT_IMPORTED} has no live one. */
    boolean verdictMatchesReleases() {
        return switch (verdict) {
            case CURRENT, NEW_UPLOAD, NEWER_VERSION -> live != null && published != null;
            case NOT_IMPORTED -> live == null && published != null;
            case UNKNOWN -> true;
            case null -> true;
        };
    }

    /** True when a published release is known exactly when a check has succeeded. */
    boolean publishedWithLastSuccess() {
        return (published == null) == (lastSuccessAt == null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntityOrNull(live, "live")
                .valueObjectOrNull(published, "published")
                .notNull(verdict, "verdict")
                .notNull(checkedAt, "checkedAt")
                .isTrue(verdictMatchesReleases(), "verdictMatchesReleases")
                .isTrue(publishedWithLastSuccess(), "publishedWithLastSuccess")
                .when(checkedAt != null, c -> c.atMostOrNull(lastSuccessAt, checkedAt, "lastSuccessAt"));
    }
}
