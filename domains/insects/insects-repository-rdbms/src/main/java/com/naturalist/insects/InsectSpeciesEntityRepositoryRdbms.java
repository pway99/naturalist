package com.naturalist.insects;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.habitat.HabitatZone;
import com.naturalist.habitat.VerticalLayer;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for the {@link InsectSpeciesInfo} aggregate — the bottom of the insect Linnaean chain.
 * The upward reference to {@link InsectGenusInfo} is stored as {@code genus_id}, resolved from the genus
 * name by nested-select on write and recovered by JOIN on read; a species whose genus is absent
 * inserts zero rows, which becomes {@link EntityNotFoundException}. Reads assemble each parent with
 * its five child collections ({@code commonNames}, {@code protectedStages}, habitat {@code zones} and
 * {@code layers}, and the ordered {@code supportingPlants}) loaded in one batched query per child
 * type keyed on the species-name set — a page of species costs six selects, not six-per-species.
 * Writes persist the parent then the children (each child insert nested-selects the parent id from
 * the name); an update replaces the child rows wholesale. Each write spans six tables, so it runs
 * through {@link InsectSpeciesTransaction} as one transaction. The seven owned value objects are
 * reconstructed only when their null-group presence condition holds, so an all-null species (every
 * species but {@code battus-philenor} in the seed) round-trips with all VOs absent.
 */
@DomainService
class InsectSpeciesEntityRepositoryRdbms
        extends AbstractEntityRepository<InsectSpeciesName, InsectSpeciesInfo>
        implements InsectRepository.SpeciesRepository {

    private final InsectSpeciesMapper mapper;
    private final InsectSpeciesTransaction transaction;

    InsectSpeciesEntityRepositoryRdbms(InsectSpeciesMapper mapper, InsectSpeciesTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<InsectSpeciesInfo> doGetByName(InsectSpeciesName name) {
        InsectSpeciesDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<InsectSpeciesInfo> doGetByNameSet(Set<InsectSpeciesName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(InsectSpeciesName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<InsectSpeciesInfo> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<InsectSpeciesDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<InsectSpeciesDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<InsectSpeciesInfo> content = assemble(parents, names);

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
    protected void doInsert(InsectSpeciesInfo entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(InsectSpeciesInfo entity) {
        transaction.update(entity);
    }

    @Override
    protected InsectSpeciesInfo doSave(InsectSpeciesInfo entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<InsectSpeciesInfo> getByGenusName(InsectGenusName genusName) {
        observer().arguments("getByGenusName", i -> i.entityName(genusName, "genusName"))
                .throwWhenInvalid();
        List<InsectSpeciesDbo> parents = mapper.selectByGenusName(NamedValues.value(genusName));
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    @Override
    public List<InsectSpeciesInfo> getByGenusNames(Set<InsectGenusName> genusNames) {
        observer().arguments("getByGenusNames", i -> i.entityNameCollection(genusNames, "genusNames"))
                .throwWhenInvalid();
        if (genusNames.isEmpty()) return List.of();
        Set<String> genusSlugs = genusNames.stream().map(InsectGenusName::value).collect(Collectors.toSet());
        List<InsectSpeciesDbo> parents = mapper.selectByGenusNames(genusSlugs);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    @Override
    public List<InsectSpeciesInfo> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return List.of();
        Set<String> ids = pages.stream().map(p -> NamedValues.value(p)).collect(Collectors.toSet());
        List<InsectSpeciesDbo> parents = mapper.selectByEolPages(ids);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    /** Assemble aggregates from parent rows + one batched load per child table. */
    private List<InsectSpeciesInfo> assemble(List<InsectSpeciesDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();

        Map<String, Set<CommonName>> commonNames = mapper.selectCommonNames(names).stream()
                .collect(Collectors.groupingBy(cn -> cn.speciesName,
                        Collectors.mapping(InsectSpeciesCommonNameDbo::toCommonName, Collectors.toSet())));
        Map<String, Set<LifeStageKind>> protectedStages = mapper.selectProtectedStages(names).stream()
                .collect(Collectors.groupingBy(ps -> ps.speciesName,
                        Collectors.mapping(InsectSpeciesProtectedStageDbo::toStageKind, Collectors.toSet())));
        Map<String, Set<HabitatZone>> zones = mapper.selectHabitatZones(names).stream()
                .collect(Collectors.groupingBy(hz -> hz.speciesName,
                        Collectors.mapping(InsectSpeciesHabitatZoneDbo::toZone, Collectors.toSet())));
        Map<String, Set<VerticalLayer>> layers = mapper.selectHabitatLayers(names).stream()
                .collect(Collectors.groupingBy(hl -> hl.speciesName,
                        Collectors.mapping(InsectSpeciesHabitatLayerDbo::toLayer, Collectors.toSet())));
        Map<String, List<String>> supportingPlants = mapper.selectSupportingPlants(names).stream()
                .collect(Collectors.groupingBy(sp -> sp.speciesName,
                        Collectors.mapping(InsectSpeciesSupportingPlantDbo::toPlant, Collectors.toList())));

        return parents.stream()
                .map(p -> p.toEntity(
                        commonNames.getOrDefault(p.name, Set.of()),
                        protectedStages.getOrDefault(p.name, Set.of()),
                        zones.getOrDefault(p.name, Set.of()),
                        layers.getOrDefault(p.name, Set.of()),
                        supportingPlants.getOrDefault(p.name, List.of())))
                .toList();
    }
}
