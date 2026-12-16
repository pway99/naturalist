package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.Identification;
import com.naturalist.observation.OrganismObservation;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for arachnid {@link OrganismObservation}s — a surrogate-UUID entity whose only
 * multi-valued member is the identification's {@code alternatives}, loaded one batched query per page
 * (keyed on the observation-id set), so a page costs two selects, not two-per-observation. The
 * polymorphic {@code subject} and the naturalist {@code observedBy} are stored flat and rebuilt
 * in-module.
 *
 * <p>Each write spans several tables, so it runs through {@link ArachnidObservationTransaction} as one
 * transaction.
 */
@DomainService
class ArachnidObservationEntityRepositoryRdbms
        extends AbstractEntityRepository<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>>
        implements ArachnidRepository.ObservationRepository {

    private final ArachnidObservationMapper mapper;
    private final ArachnidObservationTransaction transaction;

    ArachnidObservationEntityRepositoryRdbms(ArachnidObservationMapper mapper,
                                             ArachnidObservationTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<OrganismObservation<ArachnidObservationId, ArachnidRankName>> doGetByName(ArachnidObservationId id) {
        ArachnidObservationDbo dbo = mapper.selectById(NamedValues.value(id).toString());
        if (dbo == null) return Optional.empty();
        return Optional.of(assemble(List.of(dbo)).get(0));
    }

    @Override
    protected List<OrganismObservation<ArachnidObservationId, ArachnidRankName>> doGetByNameSet(
            Set<ArachnidObservationId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<OrganismObservation<ArachnidObservationId, ArachnidRankName>> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ArachnidObservationDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<OrganismObservation<ArachnidObservationId, ArachnidRankName>> content =
                assemble(rows.stream().limit(pageSize).toList());

        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (request.lookahead() > 0 && immediateMore) {
            int window = request.lookahead() * pageSize + 1;
            int beyond = mapper.countInWindow(request.offset() + pageSize, window);
            pagesAheadKnown = Math.min(request.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > request.lookahead() * pageSize;
        } else if (request.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    @Override
    protected void doInsert(OrganismObservation<ArachnidObservationId, ArachnidRankName> entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(OrganismObservation<ArachnidObservationId, ArachnidRankName> entity) {
        transaction.update(entity);
    }

    @Override
    protected OrganismObservation<ArachnidObservationId, ArachnidRankName> doSave(
            OrganismObservation<ArachnidObservationId, ArachnidRankName> entity) {
        transaction.save(entity);
        return entity;
    }

    /** Assemble observations from parent rows + one batched candidate load, grouped/ordered by ordinal. */
    @Override
    public void deleteAll(Set<ArachnidObservationId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        transaction.deleteAll(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
    }

    private List<OrganismObservation<ArachnidObservationId, ArachnidRankName>> assemble(List<ArachnidObservationDbo> parents) {
        if (parents.isEmpty()) return List.of();
        Set<String> ids = parents.stream().map(p -> p.id).collect(Collectors.toSet());
        Map<String, List<Identification.Candidate>> candidates = mapper.selectCandidates(ids).stream()
                .collect(Collectors.groupingBy(c -> c.observationId,
                        Collectors.mapping(ArachnidObservationCandidateDbo::toCandidate, Collectors.toList())));
        return parents.stream()
                .map(p -> p.toEntity(candidates.getOrDefault(p.id, List.of())))
                .toList();
    }
}
