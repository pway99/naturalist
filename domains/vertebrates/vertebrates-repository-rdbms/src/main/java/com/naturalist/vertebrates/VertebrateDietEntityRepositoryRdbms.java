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

/** RDBMS adapter for {@link VertebrateDiet}, whose foods are loaded in one batched query. */
@DomainService
class VertebrateDietEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateDietId, VertebrateDiet>
        implements VertebrateRepository.DietRepository {

    private final VertebrateDietMapper mapper;
    private final VertebrateDietTransaction transaction;

    VertebrateDietEntityRepositoryRdbms(VertebrateDietMapper mapper, VertebrateDietTransaction transaction) {
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<VertebrateDiet> doGetByName(VertebrateDietId id) {
        VertebrateDietDbo row = mapper.selectById(NamedValues.value(id).toString());
        return row == null ? Optional.empty() : Optional.of(assemble(List.of(row)).getFirst());
    }

    @Override
    protected List<VertebrateDiet> doGetByNameSet(Set<VertebrateDietId> ids) {
        if (ids.isEmpty()) return List.of();
        List<VertebrateDietDbo> rows = mapper.selectByIdSet(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
        return assemble(rows);
    }

    @Override
    protected Page<VertebrateDiet> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateDietDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<VertebrateDietDbo> onThisPage = rows.stream().limit(pageSize).toList();
        List<VertebrateDiet> content = assemble(onThisPage);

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
    protected void doInsert(VertebrateDiet entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(VertebrateDiet entity) {
        transaction.update(entity);
    }

    @Override
    protected VertebrateDiet doSave(VertebrateDiet entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<VertebrateDiet> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<VertebrateDietDbo> rows = mapper.selectBySubjects(subjects.stream().map(RankCriteria::of).toList());
        return assemble(rows);
    }

    /** The facts of {@code rows}, their foods read in one select. */
    private List<VertebrateDiet> assemble(List<VertebrateDietDbo> rows) {
        if (rows.isEmpty()) return List.of();
        Map<String, Set<VertebrateFood>> foods = mapper.selectValues(rows.stream().map(row -> row.id).toList()).stream()
                .collect(Collectors.groupingBy(value -> value.dietId,
                        Collectors.mapping(VertebrateDietFoodDbo::toFood, Collectors.toSet())));
        return rows.stream()
                .map(row -> row.toEntity(foods.getOrDefault(row.id, Set.of())))
                .toList();
    }
}
