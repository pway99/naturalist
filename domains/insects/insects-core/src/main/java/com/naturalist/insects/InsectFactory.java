package com.naturalist.insects;

import com.naturalist.insects.InsectEntityCollections.ImageGallery;
import com.naturalist.insects.lifestage.InsectLifeStageQuery;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Name-keyed, rank-polymorphic assembly of the full {@link Insect} read model.
 * Resolves the rank chain from the given {@link InsectRankName} upward to the
 * order, fetches images, life stages, and citations, then composes the result
 * into an {@link Insect}.
 *
 * <ul>
 *   <li>{@link InsectSpeciesName}  → species + genus + family + order</li>
 *   <li>{@link InsectGenusName}    → genus + family + order</li>
 *   <li>{@link InsectFamilyName}   → family + order</li>
 *   <li>{@link InsectOrderName}    → order only</li>
 *   <li>{@link InsectSubspeciesName} → {@link Optional#empty()} (no entity exists yet)</li>
 * </ul>
 *
 * <p>The ancestor rank chain is resolved <em>once</em> per build — each ancestor entity is
 * fetched a single time and its {@link InsectRankName} folded into the lineage set that
 * {@link InsectCitationQueryImpl#findByAncestry} and {@link InsectFeatureQueryImpl#findByAncestry}
 * both consume. Before this, the citation query, the feature query, and this factory each
 * walked the chain independently, so every ancestor's {@code getByName} fired three times per
 * page — the N+1 the runtime select gate flags.
 */
class InsectFactory {

    private static final Observer observer = Observer.forClass(InsectFactory.class);
    private final InsectQuery.SpeciesQuery speciesQuery;
    private final InsectQuery.ImageQuery imageQuery;
    private final InsectQuery.GenusQuery genusQuery;
    private final InsectQuery.FamilyQuery familyQuery;
    private final InsectQuery.OrderQuery orderQuery;
    private final InsectLifeStageQuery lifeStageQuery;
    private final InsectCitationQueryImpl citationQuery;
    private final InsectFeatureQueryImpl featureQuery;
    private final InsectQuery.FunctionalRoleQuery roleQuery;
    private final InsectLifeStages lifeStages;

    InsectFactory(InsectQuery.SpeciesQuery speciesQuery,
                  InsectQuery.ImageQuery imageQuery,
                  InsectQuery.GenusQuery genusQuery,
                  InsectQuery.FamilyQuery familyQuery,
                  InsectQuery.OrderQuery orderQuery,
                  InsectLifeStageQuery lifeStageQuery,
                  InsectCitationQueryImpl citationQuery,
                  InsectFeatureQueryImpl featureQuery,
                  InsectQuery.FunctionalRoleQuery roleQuery,
                  InsectLifeStages lifeStages) {
        Objects.requireNonNull(speciesQuery, "speciesQuery");
        Objects.requireNonNull(imageQuery, "imageQuery");
        Objects.requireNonNull(genusQuery, "genusQuery");
        Objects.requireNonNull(familyQuery, "familyQuery");
        Objects.requireNonNull(orderQuery, "orderQuery");
        Objects.requireNonNull(lifeStageQuery, "lifeStageQuery");
        Objects.requireNonNull(citationQuery, "citationQuery");
        Objects.requireNonNull(featureQuery, "featureQuery");
        Objects.requireNonNull(roleQuery, "roleQuery");
        Objects.requireNonNull(lifeStages, "lifeStages");
        this.speciesQuery = speciesQuery;
        this.imageQuery = imageQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
        this.lifeStageQuery = lifeStageQuery;
        this.citationQuery = citationQuery;
        this.featureQuery = featureQuery;
        this.roleQuery = roleQuery;
        this.lifeStages = lifeStages;
    }

    Optional<Insect> buildByName(InsectRankName name) {
        MethodObserver methodObserver = observer.forMethod("buildByName");
        methodObserver.arguments(i -> i.identifier(name, "name")).throwWhenInvalid();
        // Each rank read is observed at WARN and handed on; an upward FK is followed only when valid.
        return switch (name) {
            case InsectSpeciesName sn -> speciesQuery.getByName(sn).map(species -> {
                methodObserver.state(s -> s.observable(species, "species")).observe(Level.WARN);
                Optional<InsectGenusInfo> genus = parent(methodObserver, species.genusName(), "genusName", genusQuery::getByName);
                Optional<InsectFamilyInfo> family = genus.flatMap(g -> {
                    methodObserver.state(s -> s.observable(g, "genus")).observe(Level.WARN);
                    return parent(methodObserver, g.familyName(), "familyName", familyQuery::getByName);
                });
                Optional<InsectOrderInfo> order = family.flatMap(f -> {
                    methodObserver.state(s -> s.observable(f, "family")).observe(Level.WARN);
                    return parent(methodObserver, f.orderName(), "orderName", orderQuery::getByName);
                });
                Set<InsectRankName> ancestry = lineage(sn,
                        genus.map(InsectGenusInfo::name), family.map(InsectFamilyInfo::name), order.map(InsectOrderInfo::name));
                Insect insect = base(sn, ancestry)
                        .withSpecies(InsectSpecies.of(species))
                        .withChildren(List.of());
                if (genus.isPresent()) insect = insect.withGenus(InsectGenus.of(genus.get()));
                if (family.isPresent()) insect = insect.withFamily(InsectFamily.of(family.get()));
                if (order.isPresent()) insect = insect.withOrder(InsectOrder.of(order.get()));
                return observe(methodObserver, withOrderedStages(insect, lifeStages.stagesOf(species,
                        genus.orElse(null), family.orElse(null), order.orElse(null))));
            });
            case InsectGenusName gn -> genusQuery.getByName(gn).map(genus -> {
                methodObserver.state(s -> s.observable(genus, "genus")).observe(Level.WARN);
                Optional<InsectFamilyInfo> family = parent(methodObserver, genus.familyName(), "familyName", familyQuery::getByName);
                Optional<InsectOrderInfo> order = family.flatMap(f -> {
                    methodObserver.state(s -> s.observable(f, "family")).observe(Level.WARN);
                    return parent(methodObserver, f.orderName(), "orderName", orderQuery::getByName);
                });
                Set<InsectRankName> ancestry = lineage(gn,
                        family.map(InsectFamilyInfo::name), order.map(InsectOrderInfo::name));
                Insect insect = base(gn, ancestry)
                        .withGenus(InsectGenus.of(genus))
                        .withChildren(speciesChildren(gn));
                if (family.isPresent()) insect = insect.withFamily(InsectFamily.of(family.get()));
                if (order.isPresent()) insect = insect.withOrder(InsectOrder.of(order.get()));
                return observe(methodObserver, withOrderedStages(insect, lifeStages.stagesOf(genus)));
            });
            case InsectFamilyName fn -> familyQuery.getByName(fn).map(family -> {
                methodObserver.state(s -> s.observable(family, "family")).observe(Level.WARN);
                Optional<InsectOrderInfo> order = parent(methodObserver, family.orderName(), "orderName", orderQuery::getByName);
                Set<InsectRankName> ancestry = lineage(fn, order.map(InsectOrderInfo::name));
                Insect insect = base(fn, ancestry)
                        .withFamily(InsectFamily.of(family))
                        .withChildren(genusChildren(fn));
                if (order.isPresent()) insect = insect.withOrder(InsectOrder.of(order.get()));
                return observe(methodObserver, withOrderedStages(insect, lifeStages.stagesOf(family)));
            });
            case InsectOrderName on -> orderQuery.getByName(on).map(order -> observe(methodObserver,
                    base(on, lineage(on)).withOrder(InsectOrder.of(order)).withChildren(familyChildren(on))));
            case InsectSubspeciesName _ -> Optional.empty();
        };
    }

    /**
     * The ancestor a rank names. A missing or malformed name is counted and not looked up: the read model ends at the
     * rank that holds it, which still carries the name for the page to show.
     */
    private static <NAME extends InsectRankName, RANK> Optional<RANK> parent(MethodObserver methodObserver,
                                                                             @Nullable NAME name, String label,
                                                                             Function<NAME, Optional<RANK>> read) {
        return methodObserver.state(s -> s
                .identifier(name, label))
                .observe(Level.WARN)
                .isNotValid() ? Optional.empty() : read.apply(name);
    }

    /** The stages in the biological sequence for this rank; the stage query alone returns repository order. */
    private static Insect withOrderedStages(Insect insect, List<LifeStageKind> sequence) {
        return insect.withLifeStages(insect.lifeStages().orderedBy(sequence));
    }

    /** The rank-keyed attributes every Insect carries, whatever the rank. Citations and features
     *  are resolved over the pre-computed {@code ancestry} so the chain is walked only once. */
    private Insect base(InsectRankName name, Set<InsectRankName> ancestry) {
        return Insect.empty()
                .withObservations(imageQuery.forParentName(name))
                .withLifeStages(lifeStageQuery.lifeStages().forParentName(name))
                .withCitations(citationQuery.findByAncestry(name, ancestry))
                .withFeatures(featureQuery.findByAncestry(name, ancestry))
                .withRole(roleQuery.getByParentName(name).orElse(null));
    }

    /** The subject's lineage as an ancestor-first ordered set (order → … → subject), built from
     *  the already-resolved ancestor names — mirrors {@link InsectAncestryResolver#ancestry}
     *  without a second walk. The ancestors are supplied subject-upward; each present one is the
     *  parent of the previous, so the chain stops at the first gap. */
    @SafeVarargs
    private Set<InsectRankName> lineage(InsectRankName subject, Optional<? extends InsectRankName>... ancestors) {
        List<InsectRankName> subjectFirst = new ArrayList<>();
        subjectFirst.add(subject);
        for (Optional<? extends InsectRankName> ancestor : ancestors) {
            ancestor.ifPresent(subjectFirst::add);
        }
        LinkedHashSet<InsectRankName> ancestorFirst = new LinkedHashSet<>();
        for (int i = subjectFirst.size() - 1; i >= 0; i--) {
            ancestorFirst.add(subjectFirst.get(i));
        }
        return ancestorFirst;
    }

    private List<InsectTaxon> familyChildren(InsectOrderName orderName) {
        List<InsectFamilyInfo> families = familyQuery.forOrderName(orderName).stream().toList();
        ImageGallery gallery = imageQuery.forRankHierarchies(rootSet(families, InsectFamilyInfo::name));
        return families.stream()
                .map(f -> (InsectTaxon) InsectFamily.of(f, gallery.forEntity(f.name())))
                .sorted(Comparator.comparing(v -> v.name().value()))
                .toList();
    }

    private List<InsectTaxon> genusChildren(InsectFamilyName familyName) {
        List<InsectGenusInfo> genera = genusQuery.forFamilyName(familyName).stream().toList();
        ImageGallery gallery = imageQuery.forRankHierarchies(rootSet(genera, InsectGenusInfo::name));
        return genera.stream()
                .map(g -> (InsectTaxon) InsectGenus.of(g, gallery.forEntity(g.name())))
                .sorted(Comparator.comparing(v -> v.name().value()))
                .toList();
    }

    private List<InsectTaxon> speciesChildren(InsectGenusName genusName) {
        List<InsectSpeciesInfo> species = speciesQuery.forGenusName(genusName).stream().toList();
        ImageGallery gallery = imageQuery.forRankHierarchies(rootSet(species, InsectSpeciesInfo::name));
        return species.stream()
                .map(s -> (InsectTaxon) InsectSpecies.of(s, gallery.forEntity(s.name())))
                .sorted(Comparator.comparing(v -> v.name().value()))
                .toList();
    }

    /** The child ranks as a set of {@link InsectRankName} roots for one batched image-gallery
     *  query, replacing a per-child {@code forRankHierarchy}/{@code forParentName} fan-out. */
    private static <T> Set<InsectRankName> rootSet(List<T> children, Function<T, ? extends InsectRankName> name) {
        return children.stream()
                .map(name)
                .map(n -> (InsectRankName) n)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Observes the built read model under the caller's method, at WARN, and hands it on. */
    private static Insect observe(MethodObserver methodObserver, Insect insect) {
        methodObserver.state(s -> s.readModel(insect, "insect")).observe(Level.WARN);
        return insect;
    }
}
