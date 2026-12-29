package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.Identification;
import com.naturalist.observation.OrganismObservation;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for vertebrate {@link OrganismObservation}s — a surrogate-UUID entity whose only
 * multi-valued member is the identification's {@code alternatives}, loaded one batched query per page
 * (keyed on the observation-id set), so a page costs two selects, not two-per-observation. The
 * polymorphic {@code subject} and the naturalist {@code observedBy} are stored flat and rebuilt
 * in-module.
 *
 * <p>Each write spans several tables, so it runs through {@link VertebrateObservationTransaction} as one
 * transaction.
 */
@DomainService
class VertebrateObservationEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>>
        implements VertebrateRepository.ObservationRepository {

    private final VertebrateObservationMapper mapper;
    private final VertebrateObservationTransaction transaction;

    VertebrateObservationEntityRepositoryRdbms(VertebrateObservationMapper mapper,
                                               VertebrateObservationTransaction transaction) {
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<OrganismObservation<VertebrateObservationId, VertebrateRankName>> doGetByName(VertebrateObservationId id) {
        VertebrateObservationDbo dbo = mapper.selectById(NamedValues.value(id).toString());
        if (dbo == null) return Optional.empty();
        return Optional.of(assemble(List.of(dbo)).get(0));
    }

    @Override
    protected List<OrganismObservation<VertebrateObservationId, VertebrateRankName>> doGetByNameSet(
            Set<VertebrateObservationId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<OrganismObservation<VertebrateObservationId, VertebrateRankName>> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateObservationDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<OrganismObservation<VertebrateObservationId, VertebrateRankName>> content =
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
    protected void doInsert(OrganismObservation<VertebrateObservationId, VertebrateRankName> entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(OrganismObservation<VertebrateObservationId, VertebrateRankName> entity) {
        transaction.update(entity);
    }

    @Override
    protected OrganismObservation<VertebrateObservationId, VertebrateRankName> doSave(
            OrganismObservation<VertebrateObservationId, VertebrateRankName> entity) {
        transaction.save(entity);
        return entity;
    }

    /** Assemble observations from parent rows + one batched candidate load, grouped/ordered by ordinal. */
    @Override
    public void deleteAll(Set<VertebrateObservationId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        transaction.deleteAll(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
    }

    private List<OrganismObservation<VertebrateObservationId, VertebrateRankName>> assemble(List<VertebrateObservationDbo> parents) {
        if (parents.isEmpty()) return List.of();
        Set<String> ids = parents.stream().map(p -> p.id).collect(Collectors.toSet());
        Map<String, List<Identification.Candidate>> candidates = mapper.selectCandidates(ids).stream()
                .collect(Collectors.groupingBy(c -> c.observationId,
                        Collectors.mapping(VertebrateObservationCandidateDbo::toCandidate, Collectors.toList())));
        return parents.stream()
                .map(p -> p.toEntity(candidates.getOrDefault(p.id, List.of())))
                .toList();
    }
}
