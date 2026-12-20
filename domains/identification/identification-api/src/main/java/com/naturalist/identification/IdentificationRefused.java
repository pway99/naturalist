package com.naturalist.identification;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * The port-level refusal of an identification attempt: the one type an adapter can catch
 * without depending on {@code usage-api} or the resilience kernel.
 *
 * <p>{@code detail} carries the budget's limit-kind name (for example {@code MONTHLY}) so the
 * adapter can word the message without importing {@code usage-api}. {@code resetAt} is when
 * the refusal is expected to lift, if known.
 *
 * <p>Shared across organism domains. The identification pipeline itself joins this kernel when
 * plants identification is built.
 */
public final class IdentificationRefused extends RuntimeException {

    /** Why the attempt was refused. */
    public enum Reason {
        RATE_LIMITED,
        BUDGET_EXHAUSTED,
        /**
         * Too many identifications are already in flight; the caller may retry in a few seconds.
         * Raised by the {@code vision.identification} bulkhead, before any budget is reserved.
         */
        BUSY,
        /**
         * EOL placed the answer under no receiver's anchor, though the model named one of them: the model and
         * EOL disagree on what the organism is, so nothing is kept. Raised after the vision call, so it costs
         * one identification.
         */
        UNPLACEABLE,
        /**
         * A correction named an EOL page the imported hierarchy does not hold, or no release is imported. Nothing is
         * written or charged.
         */
        UNKNOWN_PAGE,
        /**
         * A correction named an EOL page whose rank is not one the receivers identify to (order, family, genus or
         * species); {@code detail} carries EOL's rank, if it has one. Nothing is written or charged.
         */
        RANK_NOT_IDENTIFIABLE,
        /**
         * A correction named an EOL page whose lineage holds no receiver's anchor: EOL places it outside the
         * organisms the app keeps. Nothing is written or charged.
         */
        NO_RECEIVER,
        /**
         * A correction would create a rank, which calls a model, and the naturalist does not hold VISION. Nothing is
         * written or charged.
         */
        NEEDS_VISION
    }

    private static final Observer observer = Observer.forClass(IdentificationRefused.class);

    private final Reason reason;
    private final @Nullable String detail;
    private final @Nullable Instant resetAt;

    public IdentificationRefused(Reason reason, @Nullable String detail, @Nullable Instant resetAt) {
        super("Identification refused: " + named(reason) + (detail == null ? "" : " (" + detail + ")"));
        this.reason = reason;
        this.detail = detail;
        this.resetAt = resetAt;
    }

    /** The reason for the message, or words in its place: an exception's constructor never throws. */
    private static String named(Reason reason) {
        return observer.arguments("named", i -> i.notNull(reason, "reason"))
                .observe(Level.WARN)
                .whenValid(() -> reason.name())
                .otherwise(() -> "no reason given");
    }

    public Reason reason() {
        return reason;
    }

    public @Nullable String detail() {
        return detail;
    }

    public @Nullable Instant resetAt() {
        return resetAt;
    }
}
