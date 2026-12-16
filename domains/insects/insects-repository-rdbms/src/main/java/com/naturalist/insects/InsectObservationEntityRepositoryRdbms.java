package com.naturalist.insects;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.Identification;
import com.naturalist.observation.OrganismObservation;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for insect {@link OrganismObservation}s. The identification's {@code alternatives} load one
 * batched query per page (keyed on the observation-id set); the polymorphic {@code subject} and naturalist
 * {@code observedBy} are stored flat and rebuilt in-module. {@code getByNaturalistAndSubjects} resolves a
 * whole subject set in one query.
 *
 * <p>Each write spans several tables, so it runs through {@link InsectObservationTransaction} as
 * one transaction.
 */
@DomainService
class InsectObservationEntityRepositoryRdbms
        extends AbstractEntityRepository<InsectObservationId, OrganismObservation<InsectObservationId, InsectRankName>>
        implements InsectRepository.ObservationRepository {

    private final InsectObservationMapper mapper;
    private final InsectObservationTransaction transaction;

    InsectObservationEntityRepositoryRdbms(InsectObservationMapper mapper,
                                           InsectObservationTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<OrganismObservation<InsectObservationId, InsectRankName>> doGetByName(InsectObservationId id) {
        InsectObservationDbo dbo = mapper.selectById(NamedValues.value(id).toString());
        if (dbo == null) return Optional.empty();
        return Optional.of(assemble(List.of(dbo)).get(0));
    }

    @Override
    protected List<OrganismObservation<InsectObservationId, InsectRankName>> doGetByNameSet(
            Set<InsectObservationId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<OrganismObservation<InsectObservationId, InsectRankName>> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<InsectObservationDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<OrganismObservation<InsectObservationId, InsectRankName>> content =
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
    protected void doInsert(OrganismObservation<InsectObservationId, InsectRankName> entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(OrganismObservation<InsectObservationId, InsectRankName> entity) {
        transaction.update(entity);
    }

    @Override
    protected OrganismObservation<InsectObservationId, InsectRankName> doSave(
            OrganismObservation<InsectObservationId, InsectRankName> entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<OrganismObservation<InsectObservationId, InsectRankName>> getByNaturalist(NaturalistName observedBy) {
        observer().arguments("getByNaturalist", i -> i.identifier(observedBy, "observedBy"))
                .throwWhenInvalid();
        return assemble(mapper.selectByNaturalist(NamedValues.value(observedBy)));
    }

    @Override
    public List<OrganismObservation<InsectObservationId, InsectRankName>> getByNaturalistAndSubjects(
            NaturalistName observedBy, Set<InsectRankName> subjects) {
        observer().arguments("getByNaturalistAndSubjects", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<InsectRankKey> keys = subjects.stream()
                .map(s -> new InsectRankKey(s.rank().name(), s.value()))
                .toList();
        return assemble(mapper.selectByNaturalistAndSubjects(NamedValues.value(observedBy), keys));
    }

    @Override
    public void deleteAll(Set<InsectObservationId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        transaction.deleteAll(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
    }

    private List<OrganismObservation<InsectObservationId, InsectRankName>> assemble(List<InsectObservationDbo> parents) {
        if (parents.isEmpty()) return List.of();
        Set<String> ids = parents.stream().map(p -> p.id).collect(Collectors.toSet());
        Map<String, List<Identification.Candidate>> candidates = mapper.selectCandidates(ids).stream()
                .collect(Collectors.groupingBy(c -> c.observationId,
                        Collectors.mapping(InsectObservationCandidateDbo::toCandidate, Collectors.toList())));
        return parents.stream()
                .map(p -> p.toEntity(candidates.getOrDefault(p.id, List.of())))
                .toList();
    }
}
