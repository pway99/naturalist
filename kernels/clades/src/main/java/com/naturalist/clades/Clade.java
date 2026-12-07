package com.naturalist.clades;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * A node in the evolutionary tree of life — Eukaryota at the root, with named
 * branches like Holometabola or Papilionidae below it. Each permit is a
 * stateless record carrying its slug, display name, four-level Durrell
 * {@link Description}, and an {@link Optional} reference to its parent
 * clade ({@link Optional#empty} at Eukaryota). Adding a clade is a
 * deliberate kernel change rather than a data-entry task — the catalog
 * is curated, reviewable, and small enough to live as code.
 * <p>
 * The clade DAG is parallel to the Linnaean rank DAG in
 * {@code kernels/taxonomy}. Ranks (Family, Genus, Species, …) are a
 * classification scheme with a fixed number of named tiers; clades are the
 * branch points biology hangs traits on. Domains attach trait declarations
 * to clades at the level where the trait originated; descendants resolve
 * those traits via {@link CladeTraversal#findTrait}, which walks the parent
 * chain looking for the nearest declaration.
 * <p>
 * The kernel holds no trait declarations of its own — those live in the
 * consuming domains (e.g. insects-api decides that Holometabola is
 * holometabolous). The kernel is pure structure: who's whose parent, and
 * the descriptive metadata that lets a UI talk about each clade. See
 * {@code docs/plans/clades-kernel.md} for the multi-phase plan.
 *
 * <h2>Jackson</h2>
 * Serialised as the {@link #slug()} string ({@link JsonValue}); deserialised
 * via {@link #of(String)} ({@link JsonCreator}). An unknown slug is observed
 * at ERROR and thrown as an {@code InvariantViolationException}; a caller
 * probing a slug that may not be a clade uses {@link #find(String)}.
 */
public sealed interface Clade
        permits Eukaryota,
        Animalia,
        Anthophila,
        Arachnida,
        Apoidea,
        Arthropoda,
        Blattodea,
        DrosophilaSensuStricto,
        Drosophilinae,
        Hemiptera,
        Holometabola,
        Insecta,
        Lepidoptera,
        Papilionidae,
        Papilionoidea,
        Sophophora,
        Termitoidae,
        Troidini,
        // Plant lineage — joins the animal side at Eukaryota via Plantae.
        // All botanical clades are supra-ordinal (above PlantOrder), so a
        // plant taxon resolves its clade by walking up to its order's placedIn.
        Plantae,
        Angiosperms,
        Magnoliids,
        Monocots,
        Commelinids,
        Eudicots,
        Superrosids,
        Rosids,
        Fabids,
        Malvids,
        Superasterids,
        Asterids,
        Lamiids,
        Campanulids {

    @JsonValue
    String slug();

    String displayName();

    Description description();

    /**
     * The parent clade, or empty at the root (Eukaryota). Cross-permit
     * references are by record instance — every record is stateless and
     * value-equal to any other instance of the same permit, so consumers
     * can compare and key on {@code parent().get()} freely. Returning
     * {@link Optional} rather than a nullable reference keeps traversal
     * call sites NPE-free without per-site null checks.
     */
    Optional<Clade> parent();

    /**
     * The clade whose slug is {@code slug}, or null, counted at {@code WARN}, when no clade has it
     * (a blank or null slug included). Jackson reads {@code placedIn} through this, so a stale slug in
     * a catalog file builds the record with no clade and its consumer decides (C1, J4), instead of
     * failing the whole load. It counts only its own lookup, not {@link #find(String)}'s argument check.
     */
    @JsonCreator
    static @Nullable Clade of(String slug) {
        Optional<Clade> found = findBySlug(slug);
        if (Observer.forClass(Clade.class).state("of", s -> s
                .isPresent(found, "clade"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return found.get();
    }

    /**
     * The clade whose slug is {@code slug}, or empty when no clade has it. For a caller that asks whether a slug
     * names a clade; {@link #of(String)} is for a slug that must. A null, blank or non-kebab slug is counted at
     * {@code WARN} ({@code Clade.find.slug}) and answers empty; a well-formed slug no clade holds is not counted.
     */
    static Optional<Clade> find(@Nullable String slug) {
        Observer.forClass(Clade.class).arguments("find", i -> i
                .kebabFormat(slug, "slug"))
                .observe(Level.WARN);
        return findBySlug(slug);
    }

    /**
     * The clade named {@code name}, or empty when no clade has its slug. A null or malformed name is counted at
     * {@code WARN} ({@code Clade.find.name}) and answers empty; a well-formed name no clade holds is not counted.
     */
    static Optional<Clade> find(@Nullable CladeName name) {
        Observer.forClass(Clade.class).arguments("find", i -> i
                .entityName(name, "name"))
                .observe(Level.WARN);
        return findBySlug(NamedValues.value(name));
    }

    private static Optional<Clade> findBySlug(@Nullable String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        Clade clade = switch (slug) {
            case "anthophila" -> new Anthophila();
            case "animalia" -> new Animalia();
            case "apoidea" -> new Apoidea();
            case "arachnida" -> new Arachnida();
            case "arthropoda" -> new Arthropoda();
            case "blattodea" -> new Blattodea();
            case "drosophila-sensu-stricto" -> new DrosophilaSensuStricto();
            case "drosophilinae" -> new Drosophilinae();
            case "eukaryota" -> new Eukaryota();
            case "hemiptera" -> new Hemiptera();
            case "holometabola" -> new Holometabola();
            case "insecta" -> new Insecta();
            case "lepidoptera" -> new Lepidoptera();
            case "papilionidae" -> new Papilionidae();
            case "papilionoidea" -> new Papilionoidea();
            case "sophophora" -> new Sophophora();
            case "termitoidae" -> new Termitoidae();
            case "troidini" -> new Troidini();
            case "plantae" -> new Plantae();
            case "angiosperms" -> new Angiosperms();
            case "magnoliids" -> new Magnoliids();
            case "monocots" -> new Monocots();
            case "commelinids" -> new Commelinids();
            case "eudicots" -> new Eudicots();
            case "superrosids" -> new Superrosids();
            case "rosids" -> new Rosids();
            case "fabids" -> new Fabids();
            case "malvids" -> new Malvids();
            case "superasterids" -> new Superasterids();
            case "asterids" -> new Asterids();
            case "lamiids" -> new Lamiids();
            case "campanulids" -> new Campanulids();
            default -> null;
        };
        return Optional.ofNullable(clade);
    }
}
