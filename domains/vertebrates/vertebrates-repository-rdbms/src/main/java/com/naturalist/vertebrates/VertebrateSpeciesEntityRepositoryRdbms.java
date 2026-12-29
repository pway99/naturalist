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
 * RDBMS adapter for the {@link VertebrateSpecies} rank record — the bottom of the vertebrate Linnaean chain.
 * The upward reference to {@link VertebrateGenus} is stored as {@code genus_id}, resolved from the genus
 * name by nested-select on write and recovered by JOIN on read; a species whose genus is absent
 * inserts zero rows, which becomes {@link EntityNotFoundException}. Reads assemble each parent with
 * its {@code commonNames} loaded in one batched query keyed on the species-name set — a page of
 * species costs two selects, not two-per-species.
 *
 * <p>Each write spans several tables, so it runs through {@link VertebrateSpeciesTransaction} as one
 * transaction.
 */
@DomainService
class VertebrateSpeciesEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateSpeciesName, VertebrateSpecies>
        implements VertebrateRepository.SpeciesRepository {

    private final VertebrateSpeciesMapper mapper;
    private final VertebrateSpeciesTransaction transaction;

    VertebrateSpeciesEntityRepositoryRdbms(VertebrateSpeciesMapper mapper,
                                           VertebrateSpeciesTransaction transaction) {
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<VertebrateSpecies> doGetByName(VertebrateSpeciesName name) {
        VertebrateSpeciesDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<VertebrateSpecies> doGetByNameSet(Set<VertebrateSpeciesName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(VertebrateSpeciesName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<VertebrateSpecies> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateSpeciesDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<VertebrateSpeciesDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<VertebrateSpecies> content = assemble(parents, names);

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
    protected void doInsert(VertebrateSpecies entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(VertebrateSpecies entity) {
        transaction.update(entity);
    }

    @Override
    protected VertebrateSpecies doSave(VertebrateSpecies entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<VertebrateSpecies> getByGenusName(VertebrateGenusName genusName) {
        observer().arguments("getByGenusName", i -> i.entityName(genusName, "genusName"))
                .throwWhenInvalid();
        List<VertebrateSpeciesDbo> parents = mapper.selectByGenusName(NamedValues.value(genusName));
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    @Override
    public List<VertebrateSpecies> getByGenusNames(Set<VertebrateGenusName> genusNames) {
        observer().arguments("getByGenusNames", i -> i.entityNameCollection(genusNames, "genusNames"))
                .throwWhenInvalid();
        if (genusNames.isEmpty()) return List.of();
        Set<String> genusSlugs = genusNames.stream().map(VertebrateGenusName::value).collect(Collectors.toSet());
        List<VertebrateSpeciesDbo> parents = mapper.selectByGenusNames(genusSlugs);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    /** Assemble records from parent rows + one batched common-name load. */
    private List<VertebrateSpecies> assemble(List<VertebrateSpeciesDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();

        Map<String, Set<CommonName>> commonNames = mapper.selectCommonNames(names).stream()
                .collect(Collectors.groupingBy(cn -> cn.speciesName,
                        Collectors.mapping(VertebrateSpeciesCommonNameDbo::toCommonName, Collectors.toSet())));

        return parents.stream()
                .map(p -> p.toEntity(commonNames.getOrDefault(p.name, Set.of())))
                .toList();
    }

    @Override
    public List<VertebrateSpecies> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return List.of();
        Set<String> ids = pages.stream().map(p -> NamedValues.value(p)).collect(Collectors.toSet());
        List<VertebrateSpeciesDbo> parents = mapper.selectByEolPages(ids);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }
}
