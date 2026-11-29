package com.naturalist.plants;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Data assertions over the genus catalog, not framework assertions.
 * <p>
 * The load-bearing one is {@link #everyPlantGenusIsCatalogued()}: M2b of the plants
 * consistency plan replaces {@code PlantSpecies.taxonomy} with a typed
 * {@code PlantGenusName genusName} and an FK constraint, and that migration is only
 * possible while every genus a plant references has a record. Nothing else fails when
 * a plant is added whose genus is absent — the gap simply reappears, and the
 * backfill has to be redone.
 */
class PlantGenusCatalogDataTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private List<PlantGenus> genera() {
        return nte.getNamed(PlantGenusTestEntitySource.class).entityStream().toList();
    }

    private List<PlantSpecies> plants() {
        return nte.getNamed(PlantSpeciesTestEntitySource.class).entityStream().toList();
    }

    private List<PlantFamily> families() {
        return nte.getNamed(PlantFamilyTestEntitySource.class).entityStream().toList();
    }

    @Test
    void everyPlantGenusIsCatalogued() {
        // The FK constraint on PlantSpeciesTestEntitySource enforces this at load time.
        // The assertion stays because it names the rule and fails with a readable message
        // listing what is missing, where the constraint failure names only the first.
        Set<String> catalogued = genera().stream()
                .map(g -> NamedValues.value(g.name()))
                .collect(Collectors.toSet());

        List<String> referenced = plants().stream()
                .map(p -> NamedValues.value(p.genusName()))
                .distinct()
                .toList();

        assertThat(catalogued)
                .as("every genus a PlantSpecies points at must have a PlantGenus record")
                .containsAll(referenced);
    }

    @Test
    void everySpeciesSlugIsItsGenusSlugPlusItsEpithet() {
        // The binomial convention, enforced. A species whose slug does not decompose this
        // way is either misfiled under the wrong genus or carrying a vernacular slug — the
        // 2026-08-16 rank audit removed five of the latter.
        assertThat(plants())
                .allSatisfy(p -> assertThat(NamedValues.value(p.name()))
                        .as("species '%s' under genus '%s' with epithet '%s'",
                                NamedValues.value(p.name()), NamedValues.value(p.genusName()), NamedValues.value(p.epithet()))
                        .isEqualTo(NamedValues.value(p.genusName()) + "-"
                                + NamedValues.value(p.epithet()).toLowerCase(java.util.Locale.ROOT)));
    }

    @Test
    void everyGenusResolvesToACataloguedFamily() {
        Set<String> familySlugs = families().stream()
                .map(f -> NamedValues.value(f.name()))
                .collect(Collectors.toSet());

        assertThat(genera())
                .allSatisfy(g -> assertThat(familySlugs)
                        .as("genus '%s' references family '%s'",
                                NamedValues.value(g.name()), NamedValues.value(g.familyName()))
                        .contains(NamedValues.value(g.familyName())));
    }

    @Test
    void eachGenusFamilyEpithetMatchesItsParentRecord() {
        // PlantGenus carries `family` locally so a chain check does not have to
        // resolve the parent. That redundancy is only safe while the two agree.
        Map<String, String> epithetBySlug = families().stream()
                .collect(Collectors.toMap(f -> NamedValues.value(f.name()), f -> NamedValues.value(f.family())));

        assertThat(genera())
                .allSatisfy(g -> assertThat(NamedValues.value(g.family()))
                        .as("genus '%s' carries family epithet '%s' but its parent "
                                + "'%s' says '%s'",
                                NamedValues.value(g.name()), NamedValues.value(g.family()),
                                NamedValues.value(g.familyName()), epithetBySlug.get(NamedValues.value(g.familyName())))
                        .isEqualTo(epithetBySlug.get(NamedValues.value(g.familyName()))));
    }

    @Test
    void everyGenusNameIsAValidSlug() {
        assertThat(genera())
                .allSatisfy(g -> assertThat(g.name().isValid())
                        .as("genus slug '%s' must be lower-kebab-case", NamedValues.value(g.name()))
                        .isTrue());
    }

    @Test
    void genusSlugIsTheLowercasedGenusEpithet() {
        assertThat(genera())
                .allSatisfy(g -> assertThat(NamedValues.value(g.name()))
                        .as("genus record '%s' should be slugged from its epithet '%s'",
                                NamedValues.value(g.name()), NamedValues.value(g.genus()))
                        .isEqualTo(NamedValues.value(g.genus()).toLowerCase(java.util.Locale.ROOT)));
    }
}
