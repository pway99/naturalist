package com.naturalist.insects.lifestage;

import com.naturalist.clades.CladeName;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.insects.InsectFamilyInfo;
import com.naturalist.insects.InsectGenusInfo;
import com.naturalist.insects.InsectOrderInfo;
import com.naturalist.insects.InsectSpeciesInfo;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.library.CladeStep;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static com.naturalist.observability.Rules.only;

/**
 * Answers "which life-stage kinds does this organism have?" by reading the ancestry of the organism's
 * {@code placedIn} clade from the tree of life ({@link TreeOfLifeQuery#ancestry}) and taking, nearest clade
 * first, the {@link Metaboly} the insects domain declares on it in {@link #METABOLY}; the answer is that
 * metaboly's {@link Metaboly#stages()}.
 *
 * <p>Per-organism stage <i>data</i> (descriptions, phenology, habitat, chemistry roles) lives on the
 * {@code LifeStage} records keyed by {@code (organismName, stageKind)}; only the <i>kind enumeration</i>
 * comes from the clade.
 *
 * <p>An unplaced organism, or one placed in a clade with no metaboly anywhere up its ancestry, resolves to
 * an empty list. There is no exception path: "no resolvable stages" is a legitimate state for in-progress
 * catalog entries. A null subject, or one whose placement is no clade name, answers an empty list and is counted at
 * WARN; so is a placement the tree does not know, which is the catalog's data to fix.
 */
@DomainService
public class InsectLifeStages {

    /**
     * The metaboly the insects domain declares on a clade. Three facts, reviewed with the code; a clade's
     * descendants inherit its metaboly unless a nearer clade declares its own.
     */
    static final Map<CladeName, Metaboly> METABOLY = Map.of(
            CladeName.of("holometabola"), new Holometabolous(),
            CladeName.of("hemiptera"), new Hemimetabolous(),
            CladeName.of("blattodea"), new Hemimetabolous());

    private static final Observer observer = Observer.forClass(InsectLifeStages.class);
    private final TreeOfLifeQuery treeOfLifeQuery;

    InsectLifeStages(TreeOfLifeQuery treeOfLifeQuery) {
        Objects.requireNonNull(treeOfLifeQuery, "treeOfLifeQuery");
        this.treeOfLifeQuery = treeOfLifeQuery;
    }

    public List<LifeStageKind> stagesOf(InsectSpeciesInfo species) {
        MethodObserver methodObserver = observer.forMethod("stagesOf");
        if (methodObserver.arguments(i -> i
                .namedEntity(species, "species", only(InsectSpeciesInfo::placedIn)))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return stagesFrom(methodObserver, species.placedIn());
    }

    public List<LifeStageKind> stagesOf(InsectGenusInfo genus) {
        MethodObserver methodObserver = observer.forMethod("stagesOf");
        if (methodObserver.arguments(i -> i
                .namedEntity(genus, "genus", only(InsectGenusInfo::placedIn)))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return stagesFrom(methodObserver, genus.placedIn());
    }

    public List<LifeStageKind> stagesOf(InsectFamilyInfo family) {
        MethodObserver methodObserver = observer.forMethod("stagesOf");
        if (methodObserver.arguments(i -> i
                .namedEntity(family, "family", only(InsectFamilyInfo::placedIn)))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return stagesFrom(methodObserver, family.placedIn());
    }

    /**
     * Resolves life-stage kinds for a species from the deepest placement in its Linnaean chain: the first
     * non-null {@code placedIn} walking species → genus → family → order, then that clade's ancestry.
     *
     * <p>The {@code species} parameter is the subject of the query: a null one answers an empty list and is
     * counted at WARN, and so does a rank whose placement is no clade name. The three parent ranks are nullable to
     * accommodate partial inputs (a chain not fully assembled). When the entire chain has no placement, the answer is
     * an empty list, the same "no exception path" contract the single-rank overloads honour.
     *
     * @see #stagesOf(InsectSpeciesInfo) for the narrow "this entity's own placement" semantics
     */
    public List<LifeStageKind> stagesOf(
            InsectSpeciesInfo species,
            @Nullable InsectGenusInfo genus,
            @Nullable InsectFamilyInfo family,
            @Nullable InsectOrderInfo order) {
        MethodObserver methodObserver = observer.forMethod("stagesOf");
        if (methodObserver.arguments(i -> i
                .namedEntity(species, "species", only(InsectSpeciesInfo::placedIn))
                .namedEntityOrNull(genus, "genus", only(InsectGenusInfo::placedIn))
                .namedEntityOrNull(family, "family", only(InsectFamilyInfo::placedIn))
                .namedEntityOrNull(order, "order", only(InsectOrderInfo::placedIn)))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        CladeName placement = firstNonNull(
                species.placedIn(),
                genus != null ? genus.placedIn() : null,
                family != null ? family.placedIn() : null,
                order != null ? order.placedIn() : null);
        return stagesFrom(methodObserver, placement);
    }

    private static @Nullable CladeName firstNonNull(@Nullable CladeName... candidates) {
        for (CladeName candidate : candidates) {
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * The metaboly a clade carries: its own declaration in {@link #METABOLY}, else its nearest ancestor's;
     * empty when none up its ancestry declares one, when {@code placedIn} is null, and (counted at WARN)
     * when the tree does not know it or it is no clade name.
     */
    public Optional<Metaboly> metabolyOf(@Nullable CladeName placedIn) {
        MethodObserver methodObserver = observer.forMethod("metabolyOf");
        // a placement that is no clade name carries no metaboly: counted, the caller's to fix
        if (methodObserver.arguments(i -> i
                .entityNameOrNull(placedIn, "placedIn"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        return metabolyOf(methodObserver, placedIn);
    }

    private List<LifeStageKind> stagesFrom(MethodObserver methodObserver, @Nullable CladeName placedIn) {
        return metabolyOf(methodObserver, placedIn)
                .map(Metaboly::stages)
                .orElse(List.of());
    }

    private Optional<Metaboly> metabolyOf(MethodObserver methodObserver, @Nullable CladeName placedIn) {
        // a placement that is no clade name carries no metaboly: counted, the catalog's data to fix
        if (methodObserver.state(s -> s
                .entityNameOrNull(placedIn, "placedIn"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        if (placedIn == null) {
            return Optional.empty();
        }
        List<CladeStep> ancestry = treeOfLifeQuery.ancestry(placedIn);
        // a placement the tree does not know carries no metaboly: counted, the catalog's data to fix
        if (methodObserver.state(s -> s
                .notEmpty(ancestry, "placedInIsKnown"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        // nearest clade first: the ancestry runs root first, so read it from its end. A malformed step is left out
        // and counted, the tree's to fix; a valid step with no name is a plain EOL node, no clade of ours.
        return ancestry.reversed().stream()
                .filter(methodObserver.validState(Level.WARN, (s, step) -> s
                        .valueObject(step, "step")))
                .map(CladeStep::name)
                .filter(Objects::nonNull)
                .map(METABOLY::get)
                .filter(Objects::nonNull)
                .findFirst();
    }
}
