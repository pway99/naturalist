package com.naturalist.insects;

import com.naturalist.catalog.DisplayName;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Assembles {@link InsectViews} presentation models from the biology {@link InsectQuery} serves.
 * Package-private: only {@link InsectViewQueryImpl} (and its tests) construct one.
 */
class InsectViewFactory {
    private static final Observer observer = Observer.forClass(InsectViewFactory.class);

    private final InsectQuery insectQuery;

    InsectViewFactory(InsectQuery insectQuery) {
        this.insectQuery = insectQuery;
    }

    /**
     * The rank page for {@code name}, empty when the catalog does not hold it. The viewer's "collected" lookup is a
     * part of the page of its own: when it fails, the failure is noticed and the page still answers the biology, with
     * an {@linkplain InsectViews.Viewer#unanswered() unanswered} viewer, so one part does not take the page down.
     */
    Optional<InsectViews.RankPage> buildRankPage(InsectRankName name, @Nullable NaturalistName viewer) {
        MethodObserver methodObserver = observer.forMethod("buildRankPage");
        methodObserver.arguments(i -> i
                .identifier(name, "name")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        Optional<Insect> found = insectQuery.getByName(name);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Insect insect = found.get();
        if (viewer == null) {
            return Optional.of(InsectViews.RankPage.anonymous(insect));
        }
        InsectEntityCollections.ObservationCollection mine;
        try {
            mine = insectQuery.observations().forNaturalistAndSubjects(viewer, Set.<InsectRankName>of(name));
        } catch (RuntimeException failure) {
            methodObserver.noticeError("observationsQuery", failure, Handling.SWALLOWED);
            return Optional.of(new InsectViews.RankPage(insect, InsectViews.Viewer.unanswered()));
        }
        Map<InsectObservationId, OrganismObservation<InsectObservationId, InsectRankName>> mineById = mine.stream()
                .collect(Collectors.toMap(OrganismObservation::id, Function.identity()));
        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> ownImages = new ArrayList<>();
        Map<InsectImageId, OrganismObservation<InsectObservationId, InsectRankName>> ownObservationByImage = new LinkedHashMap<>();
        for (OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image : insect.observations().stream().toList()) {
            OrganismObservation<InsectObservationId, InsectRankName> observation =
                    image.observationId() == null ? null : mineById.get(image.observationId());
            if (observation != null) {
                ownImages.add(image);
                ownObservationByImage.put(image.id(), observation);
            }
        }
        return Optional.of(new InsectViews.RankPage(insect, InsectViews.Viewer.of(
                !mineById.isEmpty(), InsectEntityCollections.ImageCollection.of(ownImages), ownObservationByImage)));
    }

    Page<InsectViews.SpeciesCard> speciesCards(PageRequest request, @Nullable NaturalistName viewer) {
        observer.arguments("speciesCards", i -> i
                .criteria(request, "request")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        Page<InsectSpeciesInfo> page = insectQuery.species().findPage(request);
        Set<InsectSpeciesName> names = page.content().stream().map(InsectSpeciesInfo::name).collect(Collectors.toSet());
        Set<InsectSpeciesName> collected = viewer == null || names.isEmpty() ? Set.of() : collectedAmong(viewer, names);
        return new Page<>(cards(page.content(), collected), page.pageNumber(), page.pageSize(),
                page.pagesAheadKnown(), page.moreBeyondLookahead());
    }

    Page<InsectViews.SpeciesCard> collectedBy(NaturalistName viewer, Set<InsectSpeciesName> recordedElsewhere,
                                              PageRequest request) {
        observer.arguments("collectedBy", i -> i
                .entityName(viewer, "viewer")
                .entityNameCollection(recordedElsewhere, "recordedElsewhere")
                .criteria(request, "request"))
                .throwWhenInvalid();
        Set<InsectSpeciesName> collected = insectQuery.observations().forNaturalist(viewer).stream()
                .map(OrganismObservation::subject)
                .filter(InsectSpeciesName.class::isInstance)
                .map(InsectSpeciesName.class::cast)
                .collect(Collectors.toCollection(HashSet::new));
        collected.addAll(recordedElsewhere);
        List<InsectSpeciesInfo> sorted = insectQuery.species().findByNameSet(collected).stream()
                .sorted(Comparator.comparing((InsectSpeciesInfo s) -> NamedValues.value(s.name())))
                .toList();
        int pageSize = request.pageSize();
        // long math: a huge ?page= must clamp to an empty page, not overflow the int offset.
        int from = (int) Math.min((long) request.pageNumber() * pageSize, sorted.size());
        int to = Math.min(from + pageSize, sorted.size());
        List<InsectSpeciesInfo> slice = sorted.subList(from, to);
        int remaining = sorted.size() - to;
        int lookahead = request.lookahead();
        int pagesAheadKnown = lookahead == 0 ? 0 : Math.min(lookahead, (remaining + pageSize - 1) / pageSize);
        boolean moreBeyondLookahead = remaining > lookahead * pageSize;
        Set<InsectSpeciesName> sliceNames = slice.stream().map(InsectSpeciesInfo::name).collect(Collectors.toSet());
        return new Page<>(cards(slice, sliceNames), request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    private Set<InsectSpeciesName> collectedAmong(NaturalistName viewer, Set<InsectSpeciesName> names) {
        Set<InsectRankName> subjects = new java.util.HashSet<>(names);
        return insectQuery.observations().forNaturalistAndSubjects(viewer, subjects).stream()
                .map(OrganismObservation::subject)
                .filter(InsectSpeciesName.class::isInstance)
                .map(InsectSpeciesName.class::cast)
                .collect(Collectors.toSet());
    }

    /** One batched read per card part for the whole list, then in-memory assembly in list order. */
    private List<InsectViews.SpeciesCard> cards(List<InsectSpeciesInfo> species, Set<InsectSpeciesName> collected) {
        if (species.isEmpty()) {
            return List.of();
        }
        Set<InsectSpeciesName> speciesNames = species.stream().map(InsectSpeciesInfo::name).collect(Collectors.toSet());
        Set<InsectRankName> rankNames = new java.util.HashSet<>(speciesNames);
        // Each species and genus is observed at WARN; one with no parent FK is left out of the parent batch.
        MethodObserver methodObserver = observer.forMethod("cards");
        species.forEach(s -> methodObserver.state(c -> c.observable(s, "species")).observe(Level.WARN));
        Set<InsectGenusName> genusNames = species.stream()
                .map(InsectSpeciesInfo::genusName)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<InsectRankName, List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>>> imagesByName =
                insectQuery.images().forParentNames(rankNames).stream().collect(Collectors.groupingBy(OrganismImage::parentName));
        Map<InsectRankName, InsectFunctionalRole> roleByName = insectQuery.functionalRoles().getByParentNames(rankNames).stream()
                .collect(Collectors.toMap(InsectFunctionalRole::parentName, Function.identity(),
                        (a, b) -> a)); // one role per parent is the invariant; a duplicate cannot occur, keep the first
        Map<InsectGenusName, InsectGenusInfo> genusByName = insectQuery.genera().findByNameSet(genusNames).stream()
                .collect(Collectors.toMap(InsectGenusInfo::name, Function.identity()));
        genusByName.values().forEach(g -> methodObserver.state(c -> c.observable(g, "genus")).observe(Level.WARN));
        Set<InsectFamilyName> familyNames = genusByName.values().stream()
                .map(InsectGenusInfo::familyName)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<InsectFamilyName, InsectFamilyInfo> familyByName = insectQuery.families().findByNameSet(familyNames).stream()
                .collect(Collectors.toMap(InsectFamilyInfo::name, Function.identity()));
        return species.stream().map(s -> {
            InsectGenusInfo genus = genusByName.get(s.genusName());
            InsectFamilyInfo family = genus == null ? null : familyByName.get(genus.familyName());
            return new InsectViews.SpeciesCard(s, genus, family, roleByName.get(s.name()),
                    InsectEntityCollections.ImageCollection.of(imagesByName.getOrDefault(s.name(), List.of())),
                    collected.contains(s.name()));
        }).toList();
    }

    Page<InsectViews.RankCard> orderCards(PageRequest request) {
        MethodObserver methodObserver = observer.forMethod("orderCards");
        methodObserver.arguments(i -> i.criteria(request, "request")).throwWhenInvalid();
        Page<InsectOrderInfo> page = insectQuery.orders().findPage(request);
        List<InsectOrderInfo> content = validOnly(methodObserver, page.content(), "order");
        return rankCards(page, content, o -> o.name(), InsectOrderInfo::displayName,
                o -> NamedValues.value(o.order()), o -> null, Map.of());
    }

    Page<InsectViews.RankCard> familyCards(PageRequest request) {
        MethodObserver methodObserver = observer.forMethod("familyCards");
        methodObserver.arguments(i -> i.criteria(request, "request")).throwWhenInvalid();
        Page<InsectFamilyInfo> page = insectQuery.families().findPage(request);
        List<InsectFamilyInfo> content = validOnly(methodObserver, page.content(), "family");
        Set<InsectOrderName> orderNames = content.stream().map(InsectFamilyInfo::orderName).collect(Collectors.toSet());
        Map<InsectRankName, String> labels = content.isEmpty() ? Map.of()
                : insectQuery.orders().findByNameSet(orderNames).stream()
                .collect(Collectors.toMap(InsectOrderInfo::name, o -> NamedValues.value(o.order())));
        return rankCards(page, content, f -> f.name(), InsectFamilyInfo::displayName,
                f -> NamedValues.value(f.family()), InsectFamilyInfo::orderName, labels);
    }

    Page<InsectViews.RankCard> genusCards(PageRequest request) {
        MethodObserver methodObserver = observer.forMethod("genusCards");
        methodObserver.arguments(i -> i.criteria(request, "request")).throwWhenInvalid();
        Page<InsectGenusInfo> page = insectQuery.genera().findPage(request);
        List<InsectGenusInfo> content = validOnly(methodObserver, page.content(), "genus");
        Set<InsectFamilyName> familyNames = content.stream().map(InsectGenusInfo::familyName).collect(Collectors.toSet());
        Map<InsectRankName, String> labels = content.isEmpty() ? Map.of()
                : insectQuery.families().findByNameSet(familyNames).stream()
                .collect(Collectors.toMap(InsectFamilyInfo::name, f -> NamedValues.value(f.family())));
        return rankCards(page, content, g -> g.name(), InsectGenusInfo::displayName,
                g -> NamedValues.value(g.genus()), InsectGenusInfo::familyName, labels);
    }

    /**
     * The page entities that hold their invariants, each observed at WARN under the caller's method: a list
     * request returns what it can, so an invalid one is left out rather than failing the page.
     */
    private static <E extends Observable> List<E> validOnly(MethodObserver methodObserver, List<E> entities,
                                                            String label) {
        return entities.stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.observable(e, label)))
                .toList();
    }

    /**
     * One batched subtree-gallery read for the page's valid roots ({@code content}), then in-memory assembly in
     * page order; the page's position and look-ahead come from {@code page}.
     */
    private <E> Page<InsectViews.RankCard> rankCards(Page<E> page, List<E> content,
                                                     Function<E, InsectRankName> nameOf, Function<E, String> displayOf,
                                                     Function<E, String> scientificOf, Function<E, @Nullable InsectRankName> parentOf,
                                                     Map<InsectRankName, String> parentLabels) {
        if (content.isEmpty()) {
            return new Page<>(List.of(), page.pageNumber(), page.pageSize(), page.pagesAheadKnown(), page.moreBeyondLookahead());
        }
        InsectEntityCollections.ImageGallery gallery = insectQuery.images().forRankHierarchies(content.stream().map(nameOf).collect(Collectors.toCollection(LinkedHashSet::new)));
        List<InsectViews.RankCard> cards = content.stream().map(e -> {
            InsectRankName parent = parentOf.apply(e);
            String label = parent == null ? null : parentLabels.getOrDefault(parent, parent.value());
            return new InsectViews.RankCard(nameOf.apply(e), DisplayName.of(displayOf.apply(e)),
                    ScientificName.of(scientificOf.apply(e)), parent, label,
                    gallery.forEntity(nameOf.apply(e)));
        }).toList();
        return new Page<>(cards, page.pageNumber(), page.pageSize(), page.pagesAheadKnown(), page.moreBeyondLookahead());
    }
}
