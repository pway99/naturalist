package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for the {@link VertebrateGenus} rank record. The upward reference to {@link VertebrateFamily}
 * is stored as {@code family_id}, resolved from the family name by the mapper's nested-select on
 * write and recovered by JOIN on read; a genus whose family is absent inserts zero rows, which the
 * adapter turns into {@link EntityNotFoundException}. Reads assemble the parent with its
 * {@code commonNames} loaded in one batched query keyed on the genus-name set — no N+1.
 *
 * <p>Each write spans several tables, so it runs through {@link VertebrateGenusTransaction} as one
 * transaction.
 */
@DomainService
class VertebrateGenusEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateGenusName, VertebrateGenus>
        implements VertebrateRepository.GenusRepository {

    private final VertebrateGenusMapper mapper;
    private final VertebrateGenusTransaction transaction;

    VertebrateGenusEntityRepositoryRdbms(VertebrateGenusMapper mapper, VertebrateGenusTransaction transaction) {
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<VertebrateGenus> doGetByName(VertebrateGenusName name) {
        VertebrateGenusDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<VertebrateGenus> doGetByNameSet(Set<VertebrateGenusName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(VertebrateGenusName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<VertebrateGenus> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateGenusDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<VertebrateGenusDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<VertebrateGenus> content = assemble(parents, names);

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
    protected void doInsert(VertebrateGenus entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(VertebrateGenus entity) {
        transaction.update(entity);
    }

    @Override
    protected VertebrateGenus doSave(VertebrateGenus entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<VertebrateGenus> getByFamilyName(VertebrateFamilyName familyName) {
        observer().arguments("getByFamilyName", i -> i.entityName(familyName, "familyName"))
                .throwWhenInvalid();
        List<VertebrateGenusDbo> parents = mapper.selectByFamilyName(NamedValues.value(familyName));
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    @Override
    public List<VertebrateGenus> getByFamilyNames(Set<VertebrateFamilyName> familyNames) {
        observer().arguments("getByFamilyNames", i -> i.entityNameCollection(familyNames, "familyNames"))
                .throwWhenInvalid();
        if (familyNames.isEmpty()) return List.of();
        Set<String> familySlugs = familyNames.stream().map(VertebrateFamilyName::value).collect(Collectors.toSet());
        List<VertebrateGenusDbo> parents = mapper.selectByFamilyNames(familySlugs);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    /** Assemble records from parent rows + one batched common-name load. */
    private List<VertebrateGenus> assemble(List<VertebrateGenusDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();
        Map<String, Set<CommonName>> commonNames = mapper.selectCommonNames(names).stream()
                .collect(Collectors.groupingBy(cn -> cn.genusName,
                        Collectors.mapping(VertebrateGenusCommonNameDbo::toCommonName, Collectors.toSet())));
        return parents.stream()
                .map(p -> p.toEntity(commonNames.getOrDefault(p.name, Set.of())))
                .toList();
    }

    @Override
    public List<VertebrateGenus> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return List.of();
        Set<String> ids = pages.stream().map(p -> NamedValues.value(p)).collect(Collectors.toSet());
        List<VertebrateGenusDbo> parents = mapper.selectByEolPages(ids);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }
}
