package com.naturalist.insects;

import com.naturalist.ddd.ReadModel;
import com.naturalist.insects.InsectEntityCollections.ImageCollection;
import com.naturalist.insects.lifestage.InsectLifeStageEntityCollections.LifeStageCollection;
import com.naturalist.insects.lifestage.LifeStage;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.OrganismFeatureView;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The Insect read model — sum-of-parts in-memory composition of everything known
 * about an insect in the garden, at whatever identification depth has been
 * reached.
 *
 * <p>Composes:
 * <ul>
 *   <li>{@link ImageCollection observations} — the photographic working set
 *       driving identification (catalog-read use case loads the rank's images;
 *       workflow use case loads the naturalist's gathered photos).</li>
 *   <li>The rank chain — {@code @Nullable} {@link InsectOrder},
 *       {@link InsectFamily}, {@link InsectGenus},
 *       {@link InsectSpecies}. Populated to whatever depth
 *       identification has reached, monotonically filled from the top down.</li>
 *   <li>{@link LifeStageCollection lifeStages} — the
 *       {@link com.naturalist.insects.lifestage.LifeStage} records attached to
 *       this organism (potentially spanning ranks; each carries its own
 *       {@code parentName}).</li>
 * </ul>
 *
 * <p>Not persisted — the read model's constituent parts live in their own
 * repositories. {@code Insect} is the in-memory composition that orchestrates
 * invariants across them. {@code identifiedTo()} exposes the most-specific
 * identified rank's name; the {@code with*} mutators refine the read model
 * (workflow case) or replace constituent parts.
 *
 * <p><b>Construction is always permissible.</b> The record's canonical
 * constructor never throws — invalid states (null required collections,
 * monotonic-fill violations, etc.) are reported by {@link #invariants()} when
 * a consumer asks the {@link com.naturalist.observability.Observer} to walk
 * them. This is the project's standard pattern (see {@code domains/CLAUDE.md}
 * and {@code InsectSpecies} for reference). Consumers are responsible
 * for observing at boundaries before acting on a read model.
 *
 * <p>Structural invariants declared by {@link #invariants()}:
 * <ul>
 *   <li><b>Required collections</b> — {@code observations} and
 *       {@code lifeStages} must be non-null. Use
 *       {@link ImageCollection#empty()} /
 *       {@link LifeStageCollection#empty()} for the empty state.</li>
 *   <li><b>Per-rank descent</b> — each present rank is descended into once:
 *       {@code order} via {@code readModelOrNull}, each lower rank via a
 *       {@code whenNotNull(rank, ...)} block that also carries its
 *       ancestor-presence checks. Closes the leaf-rank gap (the most-specific identified rank
 *       still gets its own invariants walked).</li>
 *   <li><b>Ancestor-presence</b> — when a child rank is set, each of its
 *       ancestor slots must also be set. Reported as path-prefixed
 *       {@code .child:ancestor} violations (e.g. {@code .species:genus},
 *       {@code .genus:family}) so the diagnostic identifies which child's
 *       expectation surfaced the missing ancestor.</li>
 *   <li><b>Cross-rank FK consistency</b> — when both child and ancestor are
 *       present, the child's typed ancestor-FK field must equal the
 *       ancestor's name. One {@code isTrue} check per direct FK on each
 *       rank entity: {@code .familyBelongsToOrder},
 *       {@code .genusBelongsToFamily}, {@code .speciesBelongsToGenus}.
 *       With the grandparent FKs removed there is exactly one path up the
 *       tree, so the former skip-level checks ({@code genusBelongsToOrder},
 *       {@code speciesBelongsToFamily}) are structurally impossible and
 *       gone.</li>
 *   <li><b>Chemical defence matches the stages</b> —
 *       {@code .protectedStagesMatchStageRoles}: the species' chemical defence
 *       protects exactly the life-stage kinds that carry a chemistry role (no
 *       defence and no roles agree); species pages only, since protected
 *       stages are a species fact. {@code InsectFactory} observes the built
 *       read model at WARN, so a drift is counted and the page still renders.</li>
 * </ul>
 *
 * <p>Cross-rank clade invariants (placement-chain monotonicity, resolvable
 * metaboly, life-stage kind conformance to the resolved {@code Metaboly}) are
 * deferred to a follow-up effort — see
 * {@code docs/plans/insect-aggregate.md} phase 3.
 *
 * @see com.naturalist.insects.lifestage.InsectLifeStages for the clade-DAG
 *      walk-up resolver used by the deferred invariants
 */
public record Insect(
        ImageCollection observations,
        @Nullable InsectOrder order,
        @Nullable InsectFamily family,
        @Nullable InsectGenus genus,
        @Nullable InsectSpecies species,
        LifeStageCollection lifeStages,
        @Nullable InsectCitations citations,
        @Nullable OrganismFeatureView<InsectRankName, InsectFeature> features,
        @Nullable InsectFunctionalRole role,
        /**
         * The entry rank's direct sub-taxa (order→families, family→genera,
         * genus→species; empty for species — no rank below it). Non-null.
         * Unlike the rank-chain permits above (whose {@code images()} are
         * always empty — they carry only the identified organism's own
         * observations), each element here carries its own populated child
         * gallery, so the rank page's child cards can render photos without
         * a separate per-card fetch.
         */
        List<InsectTaxon> children
) implements ReadModel {

    /**
     * Zero-state read model — empty observations, no rank identified, empty
     * life stages, no children. Useful as the starting point for progressive
     * refinement via the {@code with*} mutators.
     */
    public static Insect empty() {
        return new Insect(
                ImageCollection.empty(),
                null,
                null,
                null,
                null,
                LifeStageCollection.empty(),
                null,
                null,
                null,
                List.of());
    }

    /**
     * Most-specific identified rank's typed name, if any. Empty when no rank
     * is set (observations-only workflow start).
     */
    public Optional<InsectRankName> identifiedTo() {
        if (species != null) return Optional.of(species.name());
        if (genus != null) return Optional.of(genus.name());
        if (family != null) return Optional.of(family.name());
        if (order != null) return Optional.of(order.name());
        return Optional.empty();
    }

    /** The order's name, if the read model carries an order. */
    public Optional<InsectOrderName> orderName() {
        return order == null ? Optional.empty() : Optional.of(order.name());
    }

    /** True when this read model carries its order rung: every rank page resolves through it. */
    public boolean hasOrder() {
        return order != null;
    }

    /** True when this read model carries its family rung. */
    public boolean hasFamily() {
        return family != null;
    }

    /** True when this read model carries its genus rung. */
    public boolean hasGenus() {
        return genus != null;
    }

    /**
     * True when this read model carries its species rung. {@link #invariants()} walks a rank only when it is
     * present, so a consumer that needs the rank checks this rather than walking the rank a second time.
     */
    public boolean hasSpecies() {
        return species != null;
    }

    /** The family's name, if the read model carries a family. */
    public Optional<InsectFamilyName> familyName() {
        return family == null ? Optional.empty() : Optional.of(family.name());
    }

    /** The genus's name, if the read model carries a genus. */
    public Optional<InsectGenusName> genusName() {
        return genus == null ? Optional.empty() : Optional.of(genus.name());
    }

    /** The species's name, if the read model carries a species. */
    public Optional<InsectSpeciesName> speciesName() {
        return species == null ? Optional.empty() : Optional.of(species.name());
    }

    public Insect withObservations(ImageCollection observations) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withOrder(@Nullable InsectOrder order) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withFamily(@Nullable InsectFamily family) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withGenus(@Nullable InsectGenus genus) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withSpecies(@Nullable InsectSpecies species) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withLifeStages(LifeStageCollection lifeStages) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withCitations(@Nullable InsectCitations citations) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withFeatures(@Nullable OrganismFeatureView<InsectRankName, InsectFeature> features) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withRole(@Nullable InsectFunctionalRole role) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    public Insect withChildren(List<InsectTaxon> children) {
        return new Insect(observations, order, family, genus, species, lifeStages, citations, features, role, children);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .behavioralCollection(observations, "observations")
                .behavioralCollection(lifeStages, "lifeStages")
                // One descent per present rank (R1): a rank's own invariants are
                // walked exactly once, in its own block. Ancestor *presence* is a
                // notNull check (not a re-descent), and the single remaining FK
                // check per rank validates the immediate-parent typed FK. With the
                // grandparent FKs removed there is exactly one path up the tree, so
                // the former skip-level checks (speciesBelongsToFamily,
                // genusBelongsToOrder) are structurally impossible and gone.
                .readModelOrNull(order, "order")
                .whenNotNull(family, f -> f
                                .readModel(family, "family")
                                .notNull(order, "family:order")
                                .isTrue(family.belongsToOrder(order), "familyBelongsToOrder")
                )
                .whenNotNull(genus, g -> g
                                .readModel(genus, "genus")
                                .notNull(family, "genus:family")
                                .isTrue(genus.belongsToFamily(family), "genusBelongsToFamily")
                )
                .whenNotNull(species, s -> s
                                .readModel(species, "species")
                                .notNull(genus, "species:genus")
                                .isTrue(species.belongsToGenus(genus), "speciesBelongsToGenus")
                )
                .readModelOrNull(citations, "citations")
                .readModelOrNull(features, "features")
                .namedEntityOrNull(role, "role")
                .observableCollection(children, "children")
                .isTrue(protectedStagesMatchStageRoles(), "protectedStagesMatchStageRoles")
        ;
    }

    /**
     * Whether the species' chemical defence protects exactly the life stages that carry a chemistry role: no
     * defence and no roles agree, as do a defence and the roles over the same stage kinds. Protected stages are a
     * species fact, so the rule holds on a read model with no species (a genus, family or order page), whatever
     * its stages carry. True when {@code lifeStages} is null, which its own check counts. Public so a consumer that
     * checks this read model part by part can check the rule with the life stages it judges.
     */
    public boolean protectedStagesMatchStageRoles() {
        if (lifeStages == null || species == null) {
            return true;
        }
        InsectSpeciesInfo.ChemicalDefense defense = species.info() == null
                ? null : species.info().chemicalDefense();
        Set<LifeStageKind> protectedStages = defense == null || defense.protectedStages() == null
                ? Set.of() : defense.protectedStages();
        Set<LifeStageKind> roled = lifeStages.stream()
                .filter(Objects::nonNull)
                .filter(stage -> stage.chemistryRole() != null)
                .map(LifeStage::kind)
                .collect(Collectors.toSet());
        return roled.equals(protectedStages);
    }

    /** The scientific name of the identified species, or empty when no species is present. */
    public String binomial() {
        return species == null ? "" : species.info().binomial(genus == null ? null : genus.info());
    }

    /** The identified species' first common name, else its binomial; empty when no species is present. */
    public String speciesDisplayName() {
        return species == null ? "" : species.info().displayName(genus == null ? null : genus.info());
    }
}
