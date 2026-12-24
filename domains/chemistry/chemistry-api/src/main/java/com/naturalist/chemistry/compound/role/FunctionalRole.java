package com.naturalist.chemistry.compound.role;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Functional role a compound plays in the field — what it <em>does</em>.
 * <p>
 * Sealed so individual roles can carry attached state if and when they need it.
 * Initial permits are stateless record types; treat them as the sealed-interface
 * equivalent of enum constants until a concrete role acquires data.
 * <p>
 * {@code FunctionalRole} extends {@link ValueObject} and provides a default no-op
 * {@link #invariants()} — stateless permits inherit it without ceremony, but the
 * validation pipeline is wired up now so promoting a permit to a stateful record
 * does not require chasing down validation call sites. {@code CompoundClassification}
 * validates {@code functionalRoles} via {@code valueObjectCollection(...)}, walking
 * whatever invariants the concrete permit declares — when a future permit overrides
 * the default, it is automatically picked up.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
        @JsonSubTypes.Type(value = FunctionalRole.Chelator.class, name = "CHELATOR"),
        @JsonSubTypes.Type(value = FunctionalRole.Fumigant.class, name = "FUMIGANT"),
        @JsonSubTypes.Type(value = FunctionalRole.BiologicalCatalyst.class, name = "BIOLOGICAL_CATALYST"),
        @JsonSubTypes.Type(value = FunctionalRole.Fertilizer.class, name = "FERTILIZER"),
        @JsonSubTypes.Type(value = FunctionalRole.Acaricide.class, name = "ACARICIDE")
})
public sealed interface FunctionalRole extends ValueObject {

    /**
     * Default no-op {@code invariants()} — stateless permits have no constraints
     * of their own. Permits that acquire state override this to declare their
     * own validation; {@code CompoundClassification} already walks each element of
     * {@code functionalRoles} via {@code valueObjectCollection(...)}, so a future
     * stateful permit is picked up automatically without call-site updates.
     */
    @Override
    default Consumer<? extends Constraints> invariants() {
        return i -> {
        };
    }

    /**
     * The stable discriminator string for this role — the same token the Jackson
     * {@code @JsonSubTypes} mapping uses. Exhaustive over the permits (compiler-guarded);
     * {@link #ofKind(String)} is its inverse. Persistence adapters use the pair to store
     * and rebuild a role as a plain column, no Jackson.
     */
    default String kind() {
        return switch (this) {
            case Chelator x -> "CHELATOR";
            case Fumigant x -> "FUMIGANT";
            case BiologicalCatalyst x -> "BIOLOGICAL_CATALYST";
            case Fertilizer x -> "FERTILIZER";
            case Acaricide x -> "ACARICIDE";
        };
    }

    /**
     * Reconstructs a role from its {@link #kind()} discriminator. Inverse of {@code kind()}; null for a
     * null or unrecognised kind, which the caller observes (a stored row's invariants check it).
     */
    static @Nullable FunctionalRole ofKind(@Nullable String kind) {
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case "CHELATOR" -> new Chelator();
            case "FUMIGANT" -> new Fumigant();
            case "BIOLOGICAL_CATALYST" -> new BiologicalCatalyst();
            case "FERTILIZER" -> new Fertilizer();
            case "ACARICIDE" -> new Acaricide();
            default -> null;
        };
    }

    record Chelator() implements FunctionalRole {
    }

    record Fumigant() implements FunctionalRole {
    }

    record BiologicalCatalyst() implements FunctionalRole {
    }

    record Fertilizer() implements FunctionalRole {
    }

    record Acaricide() implements FunctionalRole {
    }
}
