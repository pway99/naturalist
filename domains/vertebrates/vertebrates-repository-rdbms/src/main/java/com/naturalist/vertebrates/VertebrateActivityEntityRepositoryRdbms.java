package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.taxonomy.RankCriteria;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** RDBMS adapter for {@link VertebrateActivity}, whose times are loaded in one batched query. */
@DomainService
class VertebrateActivityEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateActivityId, VertebrateActivity>
        implements VertebrateRepository.ActivityRepository {

    private final VertebrateActivityMapper mapper;
    private final VertebrateActivityTransaction transaction;

    VertebrateActivityEntityRepositoryRdbms(VertebrateActivityMapper mapper, VertebrateActivityTransaction transaction) {
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<VertebrateActivity> doGetByName(VertebrateActivityId id) {
        VertebrateActivityDbo row = mapper.selectById(NamedValues.value(id).toString());
        return row == null ? Optional.empty() : Optional.of(assemble(List.of(row)).getFirst());
    }

    @Override
    protected List<VertebrateActivity> doGetByNameSet(Set<VertebrateActivityId> ids) {
        if (ids.isEmpty()) return List.of();
        List<VertebrateActivityDbo> rows = mapper.selectByIdSet(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
        return assemble(rows);
    }

    @Override
    protected Page<VertebrateActivity> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateActivityDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<VertebrateActivityDbo> onThisPage = rows.stream().limit(pageSize).toList();
        List<VertebrateActivity> content = assemble(onThisPage);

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
    protected void doInsert(VertebrateActivity entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(VertebrateActivity entity) {
        transaction.update(entity);
    }

    @Override
    protected VertebrateActivity doSave(VertebrateActivity entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<VertebrateActivity> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<VertebrateActivityDbo> rows = mapper.selectBySubjects(subjects.stream().map(RankCriteria::of).toList());
        return assemble(rows);
    }

    /** The facts of {@code rows}, their times read in one select. */
    private List<VertebrateActivity> assemble(List<VertebrateActivityDbo> rows) {
        if (rows.isEmpty()) return List.of();
        Map<String, Set<ActivityTime>> times = mapper.selectValues(rows.stream().map(row -> row.id).toList()).stream()
                .collect(Collectors.groupingBy(value -> value.activityId,
                        Collectors.mapping(VertebrateActivityTimeDbo::toActivityTime, Collectors.toSet())));
        return rows.stream()
                .map(row -> row.toEntity(times.getOrDefault(row.id, Set.of())))
                .toList();
    }
}
