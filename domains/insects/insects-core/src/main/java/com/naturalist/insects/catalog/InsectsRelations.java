package com.naturalist.insects.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRelations;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Named;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.insects.InsectFamilyInfo;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusInfo;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectImageId;
import com.naturalist.insects.InsectObservationId;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectSpeciesInfo;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.lifestage.AdultStage;
import com.naturalist.insects.lifestage.InsectLifeStageQuery;
import com.naturalist.insects.lifestage.LarvaStage;
import com.naturalist.insects.lifestage.LifeStage;
import com.naturalist.insects.lifestage.StageChemistryRole;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.resilience.ResilienceExempt;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The insects domain's share of the cross-domain relationship graph. It owns three links, all read from
 * the life stages: {@code larva eats} (a larva's host plants), {@code adult drinks nectar} (an adult's
 * nectar sources) and {@code stores as armour} (the compounds a stage's chemistry role names, one link per
 * parent and compound, explained by the text written for that chemistry; see {@link #armourWhy}).
 *
 * <h2>Inheritance</h2>
 * A stage may be attached to a genus or family. For a species in the asked refs, the links its genus and
 * family own are returned re-sourced to the species with {@code inheritedFrom} naming the owner.
 *
 * <h2>Batched</h2>
 * Each call reads each query once, over sets: the species, then the genera, then every stage touching the
 * refs (by parent, by plant and by compound). Describing reads the photos of the asked ranks once.
 */
@DomainService
@ResilienceExempt(reason = "RelationshipGraph wraps each call to this provider in the catalog.fanout timeout and breaker, so the provider injects nothing (the caller-side shape of EntityReferences).")
public class InsectsRelations implements EntityRelations {

    private static final Observer observer = Observer.forClass(InsectsRelations.class);

    private static final DomainId INSECTS = new InsectsDomain();
    private static final DomainId PLANTS = new PlantsDomain();
    private static final DomainId CHEMISTRY = new ChemistryDomain();

    private static final String KIND = "insect";
    private static final String LARVA_EATS = "larva eats";
    private static final String ADULT_DRINKS_NECTAR = "adult drinks nectar";
    private static final String STORES_AS_ARMOUR = "stores as armour";

    private final InsectQuery.SpeciesQuery species;
    private final InsectQuery.GenusQuery genera;
    private final InsectQuery.FamilyQuery families;
    private final InsectLifeStageQuery lifeStages;
    private final InsectQuery.ImageQuery images;

    public InsectsRelations(InsectQuery.SpeciesQuery species,
                            InsectQuery.GenusQuery genera,
                            InsectQuery.FamilyQuery families,
                            InsectLifeStageQuery lifeStages,
                            InsectQuery.ImageQuery images) {
        this.species = species;
        this.genera = genera;
        this.families = families;
        this.lifeStages = lifeStages;
        this.images = images;
    }

    @Override
    public DomainId domain() {
        return INSECTS;
    }

    @Override
    public Optional<EntityRef> resolve(String slug) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        // a slug typed into a URL is not always a name: counted, and answered as no such species
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        InsectSpeciesName name = InsectSpeciesName.of(slug);
        if (methodObserver.arguments(i -> i.entityName(name, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return species.getByName(name).map(found -> new EntityRef(INSECTS, found.name()));
    }

    /** The {@code InsectSpeciesName} a link names by slug, catalogued or not: what the graph may centre on before anyone catalogues it. */
    @Override
    public Optional<EntityRef> named(String slug) {
        MethodObserver methodObserver = observer.forMethod("named");
        // a slug typed into a URL is not always a name: counted, and answered as naming nothing
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        InsectSpeciesName name = InsectSpeciesName.of(slug);
        if (methodObserver.arguments(i -> i.entityName(name, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(new EntityRef(INSECTS, name));
    }

    @Override
    public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("relationsTouching");
        // a null set answers nothing; one broken ref is counted and left out, and the rest of the set is still answered
        List<EntityRef> asked = methodObserver
                .validArguments(refs, "refs", Level.WARN, (i, ref) -> i.valueObject(ref, "ref"))
                .toList();
        Set<InsectRankName> ranks = new LinkedHashSet<>();
        Set<InsectSpeciesName> speciesNames = new LinkedHashSet<>();
        Set<PlantSpeciesName> plants = new LinkedHashSet<>();
        Set<CompoundName> compounds = new LinkedHashSet<>();
        for (EntityRef ref : asked) {
            if (ref.domain().equals(INSECTS) && ref.name() instanceof InsectRankName rank) {
                ranks.add(rank);
                if (rank instanceof InsectSpeciesName speciesName) {
                    speciesNames.add(speciesName);
                }
            } else if (ref.domain().equals(PLANTS) && ref.name() instanceof PlantSpeciesName plant) {
                plants.add(plant);
            } else if (ref.domain().equals(CHEMISTRY) && ref.name() instanceof CompoundName compound) {
                compounds.add(compound);
            }
        }

        Map<InsectRankName, Set<InsectSpeciesName>> speciesUnder = speciesUnderTheirGenusAndFamily(speciesNames);
        Set<InsectRankName> owners = new LinkedHashSet<>(ranks);
        owners.addAll(speciesUnder.keySet());

        Map<LifeStageName, LifeStage> stages = new LinkedHashMap<>();
        if (!owners.isEmpty()) {
            collect(stages, lifeStages.lifeStages().forParentNames(owners).stream());
        }
        if (!plants.isEmpty()) {
            collect(stages, lifeStages.lifeStages().forPlants(plants).stream());
        }
        if (!compounds.isEmpty()) {
            collect(stages, lifeStages.lifeStages().forCompounds(compounds).stream());
        }

        List<Relation> owned = ownedRelations(stages.values().stream().toList());
        List<Relation> touching = new ArrayList<>();
        for (Relation relation : owned) {
            if (refs.contains(relation.from()) || refs.contains(relation.to())) {
                touching.add(relation);
            }
            Set<InsectSpeciesName> inheritors = speciesUnder.getOrDefault(relation.from().name(), Set.of());
            for (InsectSpeciesName inheritor : inheritors) {
                touching.add(new Relation(new EntityRef(INSECTS, inheritor), relation.label(), relation.to(),
                        relation.why(), relation.from()));
            }
        }
        return touching.stream();
    }

    @Override
    public Stream<NodeSummary> describe(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("describe");
        // a null set answers nothing; one broken ref is counted and left out, and the rest of the set is still answered
        List<EntityRef> asked = methodObserver
                .validArguments(refs, "refs", Level.WARN, (i, ref) -> i.valueObject(ref, "ref"))
                .toList();
        Set<InsectSpeciesName> speciesNames = new LinkedHashSet<>();
        Set<InsectGenusName> genusNames = new LinkedHashSet<>();
        Set<InsectFamilyName> familyNames = new LinkedHashSet<>();
        for (EntityRef ref : asked) {
            if (!ref.domain().equals(INSECTS)) {
                continue;
            }
            if (ref.name() instanceof InsectSpeciesName name) {
                speciesNames.add(name);
            } else if (ref.name() instanceof InsectGenusName name) {
                genusNames.add(name);
            } else if (ref.name() instanceof InsectFamilyName name) {
                familyNames.add(name);
            }
        }

        List<InsectSpeciesInfo> speciesInfos = speciesNames.isEmpty() ? List.of()
                : valid("species", species.findByNameSet(speciesNames).stream());
        // a species is named by its genus, so the genera read covers the asked genera and those of the species
        Set<InsectGenusName> neededGenera = new LinkedHashSet<>(genusNames);
        speciesInfos.forEach(info -> neededGenera.add(info.genusName()));
        List<InsectGenusInfo> genusInfos = neededGenera.isEmpty() ? List.of()
                : valid("genus", genera.findByNameSet(neededGenera).stream());
        List<InsectFamilyInfo> familyInfos = familyNames.isEmpty() ? List.of()
                : valid("family", families.findByNameSet(familyNames).stream());

        Map<InsectGenusName, InsectGenusInfo> genusByName = genusInfos.stream()
                .collect(Collectors.toMap(InsectGenusInfo::name, Function.identity(), (first, second) -> first));

        Set<InsectRankName> described = new LinkedHashSet<>(genusNames);
        described.addAll(speciesNames);
        described.addAll(familyNames);
        Map<InsectRankName, PhotoId> photos = newestPhotos(described);

        List<NodeSummary> summaries = new ArrayList<>();
        for (InsectSpeciesInfo info : speciesInfos) {
            InsectGenusInfo genus = genusByName.get(info.genusName());
            String latin = genus == null ? NamedValues.value(info.name())
                    : NamedValues.value(genus.genus()) + " " + NamedValues.value(info.epithet());
            String label = englishCommonName(info.commonNames()).orElse(latin);
            summaries.add(new NodeSummary(new EntityRef(INSECTS, info.name()), KIND, label,
                    genus == null ? null : latin, info.description(), true, photos.get(info.name())));
        }
        for (InsectGenusInfo info : genusInfos) {
            if (genusNames.contains(info.name())) {
                summaries.add(higherRank(info.name(), "genus", NamedValues.value(info.genus()),
                        info.commonNames(), info.description(), photos.get(info.name())));
            }
        }
        for (InsectFamilyInfo info : familyInfos) {
            summaries.add(higherRank(info.name(), "family", NamedValues.value(info.family()),
                    info.commonNames(), info.description(), photos.get(info.name())));
        }
        return summaries.stream();
    }

    private Map<InsectRankName, Set<InsectSpeciesName>> speciesUnderTheirGenusAndFamily(Set<InsectSpeciesName> speciesNames) {
        Map<InsectRankName, Set<InsectSpeciesName>> under = new LinkedHashMap<>();
        if (speciesNames.isEmpty()) {
            return under;
        }
        List<InsectSpeciesInfo> speciesInfos = valid("species", species.findByNameSet(speciesNames).stream());
        Set<InsectGenusName> genusNames = speciesInfos.stream()
                .map(InsectSpeciesInfo::genusName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<InsectGenusName, InsectGenusInfo> genusByName = genusNames.isEmpty() ? Map.of()
                : valid("genus", genera.findByNameSet(genusNames).stream()).stream()
                .collect(Collectors.toMap(InsectGenusInfo::name, Function.identity(), (first, second) -> first));
        for (InsectSpeciesInfo info : speciesInfos) {
            under.computeIfAbsent(info.genusName(), key -> new LinkedHashSet<>()).add(info.name());
            InsectGenusInfo genus = genusByName.get(info.genusName());
            if (genus != null) {
                under.computeIfAbsent(genus.familyName(), key -> new LinkedHashSet<>()).add(info.name());
            }
        }
        return under;
    }

    private void collect(Map<LifeStageName, LifeStage> into, Stream<LifeStage> stages) {
        stages.filter(observer.validState("collect", Level.WARN, (s, stage) -> s.namedEntity(stage, "stage")))
                .forEach(stage -> into.putIfAbsent(stage.name(), stage));
    }

    /** The newest photo attached at each rank itself; a rank with none is absent. One read for the whole set. */
    private Map<InsectRankName, PhotoId> newestPhotos(Set<InsectRankName> ranks) {
        if (ranks.isEmpty()) {
            return Map.of();
        }
        Map<InsectRankName, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> newest =
                valid("image", images.forParentNames(ranks).stream()).stream()
                        .collect(Collectors.toMap(OrganismImage::parentName, Function.identity(),
                                BinaryOperator.maxBy(Comparator.comparing(OrganismImage::dateAdded))));
        return newest.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().photo()));
    }

    private <T extends Named<?>> List<T> valid(String what, Stream<T> entities) {
        return entities
                .filter(observer.validState("valid", Level.WARN, (s, entity) -> s.namedEntity(entity, what)))
                .toList();
    }

    /** The links the stages' own parents own, before any is re-sourced to a species. */
    private static List<Relation> ownedRelations(List<LifeStage> stages) {
        List<Relation> relations = new ArrayList<>();
        Map<InsectRankName, Map<CompoundName, List<LifeStage>>> armour = new LinkedHashMap<>();
        for (LifeStage stage : stages) {
            EntityRef from = new EntityRef(INSECTS, (EntityName) stage.parentName());
            if (stage instanceof LarvaStage larva) {
                larva.hostPlants().forEach(plant ->
                        relations.add(new Relation(from, LARVA_EATS, new EntityRef(PLANTS, plant), stage.description(), null)));
            }
            if (stage instanceof AdultStage adult) {
                adult.nectarSources().forEach(plant ->
                        relations.add(new Relation(from, ADULT_DRINKS_NECTAR, new EntityRef(PLANTS, plant), stage.description(), null)));
            }
            StageChemistryRole role = stage.chemistryRole();
            if (role != null) {
                role.compounds().stream().distinct().forEach(compound -> armour
                        .computeIfAbsent(stage.parentName(), key -> new LinkedHashMap<>())
                        .computeIfAbsent(compound, key -> new ArrayList<>())
                        .add(stage));
            }
        }
        armour.forEach((parent, byCompound) -> byCompound.forEach((compound, named) -> relations.add(
                new Relation(new EntityRef(INSECTS, (EntityName) parent), STORES_AS_ARMOUR,
                        new EntityRef(CHEMISTRY, compound), armourWhy(named), null))));
        return relations;
    }

    /**
     * What explains an armour link, from the stages that name its compound: the first text in life order (egg, larva,
     * pupa, adult) written for the chemistry itself, else the description of the stage that acquires the compound, else
     * that of the first stage.
     */
    static Description armourWhy(List<LifeStage> named) {
        observer.arguments("armourWhy", i -> i
                .notEmpty(named, "named")
                .observableCollection(named, "named")
                .whenNotNull(named, n -> n
                        .isTrue(named.stream().allMatch(stage -> stage != null && stage.chemistryRole() != null),
                                "everyStageHasAChemistryRole")))
                .throwWhenInvalid();
        List<LifeStage> inLifeOrder = named.stream()
                .sorted(Comparator.comparing(LifeStage::kind))
                .toList();
        return inLifeOrder.stream()
                .map(stage -> stage.chemistryRole().description())
                .filter(Objects::nonNull)
                .findFirst()
                .orElseGet(() -> inLifeOrder.stream()
                        .filter(stage -> stage.chemistryRole().role() == StageChemistryRole.Role.ACQUISITION)
                        .findFirst()
                        .orElseGet(inLifeOrder::getFirst)
                        .description());
    }

    private static NodeSummary higherRank(EntityName name, String rank, String latin,
                                          Set<CommonName> commonNames, Description description,
                                          @Nullable PhotoId photo) {
        String label = englishCommonName(commonNames)
                .map(common -> common + " (" + rank + " " + latin + ")")
                .orElse(rank.substring(0, 1).toUpperCase(Locale.ROOT) + rank.substring(1) + " " + latin);
        return new NodeSummary(new EntityRef(INSECTS, name), KIND, label, latin, description, false, photo);
    }

    /** The first English common name, in the order of the labels so the answer does not depend on set order. */
    private static Optional<String> englishCommonName(@Nullable Set<CommonName> commonNames) {
        if (commonNames == null) {
            return Optional.empty();
        }
        return commonNames.stream()
                .filter(name -> name.locale() != null && "en".equals(name.locale().getLanguage()))
                .map(CommonName::label)
                .filter(Objects::nonNull)
                .min(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
    }
}
