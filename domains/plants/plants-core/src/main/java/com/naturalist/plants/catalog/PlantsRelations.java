package com.naturalist.plants.catalog;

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
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantFamily;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantGenus;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantImageId;
import com.naturalist.plants.PlantObservationId;
import com.naturalist.plants.PlantQuery;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantSpecies;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.plants.management.PlantProgram;
import com.naturalist.plants.management.PlantProgramName;
import com.naturalist.plants.management.PlantProgramQuery;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituent;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituentName;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituentQuery;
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
 * The plants domain's share of the cross-domain relationship graph. It owns two links: {@code makes}
 * (a plant to a compound it makes, explained by the constituent's description) and {@code protected by}
 * (a plant to a management program, explained by the program's description).
 *
 * <h2>Inheritance</h2>
 * A constituent or program may be recorded at a genus or family. For a species in the asked refs, the links
 * its genus and family own are returned re-sourced to the species with {@code inheritedFrom} naming the owner.
 *
 * <h2>Batched</h2>
 * Each call reads each query once, over sets: the species, then the genera, then the constituents and the
 * programs (by plant and by compound or program name). Describing reads the photos of the asked ranks once.
 */
@DomainService
@ResilienceExempt(reason = "RelationshipGraph wraps each call to this provider in the catalog.fanout timeout and breaker, so the provider injects nothing (the caller-side shape of EntityReferences).")
public class PlantsRelations implements EntityRelations {

    private static final Observer observer = Observer.forClass(PlantsRelations.class);

    private static final DomainId PLANTS = new PlantsDomain();
    private static final DomainId CHEMISTRY = new ChemistryDomain();

    private static final String PLANT_KIND = "plant";
    private static final String PROGRAM_KIND = "garden-program";
    private static final String MAKES = "makes";
    private static final String PROTECTED_BY = "protected by";

    private final PlantQuery.SpeciesQuery species;
    private final PlantQuery.GenusQuery genera;
    private final PlantQuery.FamilyQuery families;
    private final PhytochemicalConstituentQuery constituents;
    private final PlantProgramQuery programs;
    private final PlantQuery.ImageQuery images;

    public PlantsRelations(PlantQuery.SpeciesQuery species,
                           PlantQuery.GenusQuery genera,
                           PlantQuery.FamilyQuery families,
                           PhytochemicalConstituentQuery constituents,
                           PlantProgramQuery programs,
                           PlantQuery.ImageQuery images) {
        Objects.requireNonNull(species, "species");
        Objects.requireNonNull(genera, "genera");
        Objects.requireNonNull(families, "families");
        Objects.requireNonNull(constituents, "constituents");
        Objects.requireNonNull(programs, "programs");
        Objects.requireNonNull(images, "images");
        this.species = species;
        this.genera = genera;
        this.families = families;
        this.constituents = constituents;
        this.programs = programs;
        this.images = images;
    }

    @Override
    public DomainId domain() {
        return PLANTS;
    }

    @Override
    public Optional<EntityRef> resolve(String slug) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        // a slug typed into a URL is not always a name: counted, and answered as no such entry
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        PlantSpeciesName speciesName = PlantSpeciesName.of(slug);
        if (methodObserver.state(s -> s.entityName(speciesName, "speciesName")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        Optional<EntityRef> found = species.getByName(speciesName).map(plant -> new EntityRef(PLANTS, plant.name()));
        if (found.isPresent()) {
            return found;
        }
        PlantProgramName programName = PlantProgramName.of(slug);
        if (methodObserver.state(s -> s.entityName(programName, "programName")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return programs.getByName(programName).map(program -> new EntityRef(PLANTS, program.name()));
    }

    /** The {@code PlantSpeciesName} a link names by slug, catalogued or not: what the graph may centre on before anyone catalogues it. */
    @Override
    public Optional<EntityRef> named(String slug) {
        MethodObserver methodObserver = observer.forMethod("named");
        // a slug typed into a URL is not always a name: counted, and answered as naming nothing
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        PlantSpeciesName name = PlantSpeciesName.of(slug);
        if (methodObserver.state(s -> s.entityName(name, "name")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(new EntityRef(PLANTS, name));
    }

    @Override
    public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("relationsTouching");
        if (methodObserver.arguments(i -> i.notNull(refs, "refs")).observe(Level.WARN).isNotValid()) {
            return Stream.empty();
        }
        // one broken ref is counted and left out; the rest of the set is still answered
        List<EntityRef> asked = refs.stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, ref) -> s.valueObject(ref, "ref")))
                .toList();
        Set<PlantRankName> ranks = new LinkedHashSet<>();
        Set<PlantSpeciesName> speciesNames = new LinkedHashSet<>();
        Set<PlantProgramName> programNames = new LinkedHashSet<>();
        Set<CompoundName> compounds = new LinkedHashSet<>();
        for (EntityRef ref : asked) {
            if (ref.domain().equals(PLANTS) && ref.name() instanceof PlantRankName rank) {
                ranks.add(rank);
                if (rank instanceof PlantSpeciesName speciesName) {
                    speciesNames.add(speciesName);
                }
            } else if (ref.domain().equals(PLANTS) && ref.name() instanceof PlantProgramName program) {
                programNames.add(program);
            } else if (ref.domain().equals(CHEMISTRY) && ref.name() instanceof CompoundName compound) {
                compounds.add(compound);
            }
        }

        Map<PlantRankName, Set<PlantSpeciesName>> speciesUnder = speciesUnderTheirGenusAndFamily(speciesNames);
        Map<PlantProgramName, PlantProgram> programsByName = new LinkedHashMap<>();
        if (!programNames.isEmpty()) {
            valid("program", programs.findByNameSet(programNames).stream())
                    .forEach(program -> programsByName.putIfAbsent(program.name(), program));
        }
        // a program asked for by name is owned by its plant, whose links the owned read must cover
        Set<PlantRankName> owners = new LinkedHashSet<>(ranks);
        owners.addAll(speciesUnder.keySet());
        programsByName.values().forEach(program -> owners.add(program.plantName()));

        Map<PhytochemicalConstituentName, PhytochemicalConstituent> constituentsByName = new LinkedHashMap<>();
        if (!owners.isEmpty()) {
            collectConstituents(constituentsByName, constituents.forPlantNames(owners).stream());
        }
        if (!compounds.isEmpty()) {
            collectConstituents(constituentsByName, constituents.forCompoundNames(compounds).stream());
        }
        if (!owners.isEmpty()) {
            valid("program", programs.forPlantNames(owners).stream())
                    .forEach(program -> programsByName.putIfAbsent(program.name(), program));
        }

        List<Relation> owned = new ArrayList<>();
        for (PhytochemicalConstituent constituent : constituentsByName.values()) {
            owned.add(new Relation(new EntityRef(PLANTS, (EntityName) constituent.plantName()), MAKES,
                    new EntityRef(CHEMISTRY, constituent.compoundName()), constituent.description(), null));
        }
        for (PlantProgram program : programsByName.values()) {
            owned.add(new Relation(new EntityRef(PLANTS, (EntityName) program.plantName()), PROTECTED_BY,
                    new EntityRef(PLANTS, program.name()), program.description(), null));
        }

        List<Relation> touching = new ArrayList<>();
        for (Relation relation : owned) {
            if (refs.contains(relation.from()) || refs.contains(relation.to())) {
                touching.add(relation);
            }
            Set<PlantSpeciesName> inheritors = speciesUnder.getOrDefault(relation.from().name(), Set.of());
            for (PlantSpeciesName inheritor : inheritors) {
                touching.add(new Relation(new EntityRef(PLANTS, inheritor), relation.label(), relation.to(),
                        relation.why(), relation.from()));
            }
        }
        return touching.stream();
    }

    @Override
    public Stream<NodeSummary> describe(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("describe");
        if (methodObserver.arguments(i -> i.notNull(refs, "refs")).observe(Level.WARN).isNotValid()) {
            return Stream.empty();
        }
        // one broken ref is counted and left out; the rest of the set is still answered
        List<EntityRef> asked = refs.stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, ref) -> s.valueObject(ref, "ref")))
                .toList();
        Set<PlantSpeciesName> speciesNames = new LinkedHashSet<>();
        Set<PlantGenusName> genusNames = new LinkedHashSet<>();
        Set<PlantFamilyName> familyNames = new LinkedHashSet<>();
        Set<PlantProgramName> programNames = new LinkedHashSet<>();
        for (EntityRef ref : asked) {
            if (!ref.domain().equals(PLANTS)) {
                continue;
            }
            if (ref.name() instanceof PlantSpeciesName name) {
                speciesNames.add(name);
            } else if (ref.name() instanceof PlantGenusName name) {
                genusNames.add(name);
            } else if (ref.name() instanceof PlantFamilyName name) {
                familyNames.add(name);
            } else if (ref.name() instanceof PlantProgramName name) {
                programNames.add(name);
            }
        }

        List<PlantSpecies> speciesInfos = speciesNames.isEmpty() ? List.of()
                : valid("species", species.findByNameSet(speciesNames).stream());
        // a species is named by its genus, so the genera read covers the asked genera and those of the species
        Set<PlantGenusName> neededGenera = new LinkedHashSet<>(genusNames);
        speciesInfos.forEach(info -> neededGenera.add(info.genusName()));
        List<PlantGenus> genusInfos = neededGenera.isEmpty() ? List.of()
                : valid("genus", genera.findByNameSet(neededGenera).stream());
        List<PlantFamily> familyInfos = familyNames.isEmpty() ? List.of()
                : valid("family", families.findByNameSet(familyNames).stream());
        List<PlantProgram> programInfos = programNames.isEmpty() ? List.of()
                : valid("program", programs.findByNameSet(programNames).stream());

        Map<PlantGenusName, PlantGenus> genusByName = genusInfos.stream()
                .collect(Collectors.toMap(PlantGenus::name, Function.identity(), (first, second) -> first));

        Set<PlantRankName> described = new LinkedHashSet<>(genusNames);
        described.addAll(speciesNames);
        described.addAll(familyNames);
        Map<PlantRankName, PhotoId> photos = newestPhotos(described);

        List<NodeSummary> summaries = new ArrayList<>();
        for (PlantSpecies info : speciesInfos) {
            PlantGenus genus = genusByName.get(info.genusName());
            String latin = genus == null ? NamedValues.value(info.name())
                    : NamedValues.value(genus.genus()) + " " + NamedValues.value(info.epithet());
            String label = englishCommonName(info.commonNames()).orElse(latin);
            summaries.add(new NodeSummary(new EntityRef(PLANTS, info.name()), PLANT_KIND, label,
                    genus == null ? null : latin, info.description(), true, photos.get(info.name())));
        }
        for (PlantGenus info : genusInfos) {
            if (genusNames.contains(info.name())) {
                summaries.add(higherRank(info.name(), "genus", NamedValues.value(info.genus()),
                        info.commonNames(), info.description(), photos.get(info.name())));
            }
        }
        for (PlantFamily info : familyInfos) {
            summaries.add(higherRank(info.name(), "family", NamedValues.value(info.family()),
                    info.commonNames(), info.description(), photos.get(info.name())));
        }
        for (PlantProgram program : programInfos) {
            summaries.add(new NodeSummary(new EntityRef(PLANTS, program.name()), PROGRAM_KIND,
                    sentenceCase(NamedValues.value(program.name())), null, program.description(), true, null));
        }
        return summaries.stream();
    }

    private Map<PlantRankName, Set<PlantSpeciesName>> speciesUnderTheirGenusAndFamily(Set<PlantSpeciesName> speciesNames) {
        Map<PlantRankName, Set<PlantSpeciesName>> under = new LinkedHashMap<>();
        if (speciesNames.isEmpty()) {
            return under;
        }
        List<PlantSpecies> speciesInfos = valid("species", species.findByNameSet(speciesNames).stream());
        Set<PlantGenusName> genusNames = speciesInfos.stream()
                .map(PlantSpecies::genusName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<PlantGenusName, PlantGenus> genusByName = genusNames.isEmpty() ? Map.of()
                : valid("genus", genera.findByNameSet(genusNames).stream()).stream()
                .collect(Collectors.toMap(PlantGenus::name, Function.identity(), (first, second) -> first));
        for (PlantSpecies info : speciesInfos) {
            under.computeIfAbsent(info.genusName(), key -> new LinkedHashSet<>()).add(info.name());
            PlantGenus genus = genusByName.get(info.genusName());
            if (genus != null) {
                under.computeIfAbsent(genus.familyName(), key -> new LinkedHashSet<>()).add(info.name());
            }
        }
        return under;
    }

    private void collectConstituents(Map<PhytochemicalConstituentName, PhytochemicalConstituent> into,
                                     Stream<PhytochemicalConstituent> found) {
        found.filter(observer.validState("collectConstituents", Level.WARN, (s, constituent) -> s.namedEntity(constituent, "constituent")))
                .forEach(constituent -> into.putIfAbsent(constituent.name(), constituent));
    }

    /** The newest photo attached at each rank itself; a rank with none is absent. One read for the whole set. */
    private Map<PlantRankName, PhotoId> newestPhotos(Set<PlantRankName> ranks) {
        if (ranks.isEmpty()) {
            return Map.of();
        }
        Map<PlantRankName, OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> newest =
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

    private static NodeSummary higherRank(EntityName name, String rank, String latin,
                                          Set<CommonName> commonNames, Description description,
                                          @Nullable PhotoId photo) {
        String label = englishCommonName(commonNames)
                .map(common -> common + " (" + rank + " " + latin + ")")
                .orElse(rank.substring(0, 1).toUpperCase(Locale.ROOT) + rank.substring(1) + " " + latin);
        return new NodeSummary(new EntityRef(PLANTS, name), PLANT_KIND, label, latin, description, false, photo);
    }

    /** {@code pipevine-pesticide-exclusion} read as {@code Pipevine pesticide exclusion}. */
    private static String sentenceCase(String slug) {
        String words = slug.replace('-', ' ');
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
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
