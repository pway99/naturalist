package com.naturalist.insects;

import com.naturalist.data.Pages;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.FeatureViewAssembler;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.OrganismFeatureView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lineage-composite feature resolution — the feature analog of
 * {@link InsectCitationQueryImpl}. Walks the ancestry chain from the subject
 * rank up to the order, gathers feature assignments at each rank, resolves
 * the {@link InsectFeature} entities, and delegates grouping to the kernel's
 * {@link FeatureViewAssembler}, composing the result as a display-ready
 * {@link OrganismFeatureView} — one
 * {@link OrganismFeatureView.RankGroup} per contributing rank, ancestor-first,
 * ordinal-ordered within a group.
 */
@DomainService
class InsectFeatureQueryImpl implements InsectQuery.FeatureQuery {

    private static final Observer observer = Observer.forClass(InsectFeatureQueryImpl.class);
    private final InsectRepository.FeatureRepository featureRepository;
    private final InsectRepository.FeatureAssignmentRepository assignmentRepository;
    private final InsectAncestryResolver ancestryResolver;

    InsectFeatureQueryImpl(InsectRepository.FeatureRepository featureRepository,
                           InsectRepository.FeatureAssignmentRepository assignmentRepository,
                           InsectAncestryResolver ancestryResolver) {
        this.featureRepository = featureRepository;
        this.assignmentRepository = assignmentRepository;
        this.ancestryResolver = ancestryResolver;
    }

    @Override
    public OrganismFeatureView<InsectRankName, InsectFeature> findByRankName(InsectRankName subject) {
        observer.arguments("findByRankName", i -> i.identifier(subject, "subject"))
                .throwWhenInvalid();
        return findByAncestry(subject, ancestryResolver.ancestry(subject));
    }

    @Override
    public InsectEntityCollections.AssignedFeatureCollection findAssignedTo(Set<InsectRankName> ranks) {
        MethodObserver methodObserver = observer.forMethod("findAssignedTo");
        methodObserver.arguments(i -> i
                .observableCollection(ranks, "ranks"))
                .throwWhenInvalid();
        if (ranks.isEmpty()) {
            return InsectEntityCollections.AssignedFeatureCollection.empty();
        }
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> assignments =
                assignmentRepository.getByRankNames(ranks);   // batch 1, ordinal-ordered
        // An invalid assignment is counted; one with no rank or no feature is left out of the answer.
        methodObserver.state(s -> s.observableCollection(assignments, "assignments")).observe(Level.WARN);
        Set<InsectFeatureId> ids = assignments.stream()
                .map(OrganismFeatureAssignment::featureId)
                .filter(methodObserver.validState(Level.WARN, (s, featureId) -> s.entityId(featureId, "featureId")))
                .collect(Collectors.toSet());
        Map<InsectFeatureId, InsectFeature> features = new HashMap<InsectFeatureId, InsectFeature>();
        if (!ids.isEmpty()) {
            for (InsectFeature feature : featureRepository.getByEntityNameSet(ids)) {   // batch 2
                features.put(feature.id(), feature);
            }
        }
        Map<InsectRankName, List<InsectFeature>> assigned = new LinkedHashMap<InsectRankName, List<InsectFeature>>();
        for (OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> assignment : assignments) {
            InsectFeature feature = features.get(assignment.featureId());
            if (assignment.rankName() != null && feature != null) {
                assigned.computeIfAbsent(assignment.rankName(), rank -> new ArrayList<InsectFeature>()).add(feature);
            }
        }
        return InsectEntityCollections.AssignedFeatureCollection.of(assigned);
    }

    /**
     * The feature view for {@code subject}, resolved over a <em>pre-computed</em> ancestor-first
     * ancestry (order → … → subject) rather than re-walking the rank chain. The composed
     * {@code InsectFactory} resolves the lineage once and hands it here so the whole read model
     * costs a single ancestry walk; {@link #findByRankName} supplies the walk for direct callers.
     */
    OrganismFeatureView<InsectRankName, InsectFeature> findByAncestry(InsectRankName subject, Set<InsectRankName> ancestry) {
        MethodObserver methodObserver = observer.forMethod("findByAncestry");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .observableCollection(ancestry, "ancestry"))
                .throwWhenInvalid();

        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> assignments =
                assignmentRepository.getByRankNames(ancestry);   // batch 1

        Set<InsectFeatureId> allIds = assignments.stream()
                .map(OrganismFeatureAssignment::featureId)
                .filter(methodObserver.validState(Level.WARN, (s, featureId) -> s.entityId(featureId, "featureId")))
                .collect(Collectors.toSet());
        Map<InsectFeatureId, InsectFeature> resolved = new HashMap<>();
        if (!allIds.isEmpty()) {
            for (InsectFeature f : featureRepository.getByEntityNameSet(allIds)) {   // batch 2
                resolved.put(f.id(), f);
            }
        }

        OrganismFeatureView<InsectRankName, InsectFeature> view =
                FeatureViewAssembler.assemble(subject, ancestry, assignments, resolved);
        methodObserver.state(s -> s.observable(view, "featureView")).observe(Level.WARN);
        return view;
    }

    @Override
    public Set<InsectRankName> findByFeature(InsectFeatureId featureId) {
        MethodObserver methodObserver = observer.forMethod("findByFeature");
        methodObserver.arguments(i -> i.entityId(featureId, "featureId"))
                .throwWhenInvalid();

        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> assignments =
                assignmentRepository.getByFeatureId(featureId);
        // An invalid assignment is counted; one with no rank is left out of the answer.
        methodObserver.state(s -> s.observableCollection(assignments, "assignments")).observe(Level.WARN);
        return assignments.stream()
                .map(OrganismFeatureAssignment::rankName)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    @Override
    public Stream<InsectFeature> corpus() {
        return Pages.stream(1000, featureRepository::getPage);
    }
}
