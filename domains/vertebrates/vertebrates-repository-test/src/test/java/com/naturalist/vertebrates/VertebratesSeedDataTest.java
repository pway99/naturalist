package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.vertebrates.bird.BirdNestingTestEntitySource;
import com.naturalist.vertebrates.reptile.ReptileBirthTestEntitySource;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import com.naturalist.vertebrates.reptile.ReptileVenomTestEntitySource;
import com.naturalist.vertebrates.reptile.VenomStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** What the seed catalogue must hold as a whole, which no one source can check of itself. */
class VertebratesSeedDataTest {

    /** No source read for the catalogue says when these are active, so the fact is left out, not guessed. */
    private static final Set<String> ACTIVITY_NOT_KNOWN =
            Set.of("dryobates-nuttallii", "melanerpes-formicivorus", "nucifraga-columbiana");

    /** The one guide that calls it harmless says the same of garter snakes, which better sources contradict. */
    private static final Set<String> VENOM_NOT_KNOWN = Set.of("contia-tenuis");

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final Map<VertebrateRankName, VertebrateOrderName> orderOf = new HashMap<>();
    private final Map<VertebrateOrderName, VertebrateGroup> groupOf = new HashMap<>();

    @BeforeEach
    void walkEveryRankUpToItsOrder() {
        nte.getNamed(VertebrateOrderTestEntitySource.class).entityStream().forEach(order -> {
            orderOf.put(order.name(), order.name());
            groupOf.put(order.name(), order.group());
        });
        nte.getNamed(VertebrateFamilyTestEntitySource.class).entityStream()
                .forEach(family -> orderOf.put(family.name(), family.orderName()));
        nte.getNamed(VertebrateGenusTestEntitySource.class).entityStream()
                .forEach(genus -> orderOf.put(genus.name(), orderOf.get(genus.familyName())));
        nte.getNamed(VertebrateSpeciesTestEntitySource.class).entityStream()
                .forEach(species -> orderOf.put(species.name(), orderOf.get(species.genusName())));
    }

    @Test
    void holdsSixteenBirdsAndTenReptiles() {
        assertThat(species(VertebrateGroup.BIRD)).hasSize(16);
        assertThat(species(VertebrateGroup.REPTILE)).hasSize(10);
    }

    @Test
    void everyOrderIsPlacedOnTheTreeOfLife_andSnakeFamiliesAmongTheSnakes() {
        assertThat(nte.getNamed(VertebrateOrderTestEntitySource.class).entityStream())
                .allSatisfy(order -> assertThat(order.placedIn()).isEqualTo(
                        CladeName.of(order.group() == VertebrateGroup.BIRD ? "aves" : "reptilia")));
        assertThat(nte.getNamed(VertebrateFamilyTestEntitySource.class).entityStream()
                .filter(family -> CladeName.of("serpentes").equals(family.placedIn()))
                .map(family -> NamedValues.value(family.name())))
                .containsExactlyInAnyOrder("colubridae", "viperidae");
    }

    @Test
    void aGenusCarriesItsFamilysEpithet() {
        Map<VertebrateFamilyName, VertebrateFamily> families = nte.getNamed(VertebrateFamilyTestEntitySource.class)
                .entityStream()
                .collect(Collectors.toMap(VertebrateFamily::name, Function.identity()));

        assertThat(nte.getNamed(VertebrateGenusTestEntitySource.class).entityStream())
                .allSatisfy(genus -> assertThat(genus.family()).isEqualTo(families.get(genus.familyName()).family()));
    }

    @Test
    void everySpeciesHasADiet_andItsActivityWhereASourceSaysIt() {
        assertThat(subjects(VertebrateDietTestEntitySource.class))
                .containsExactlyInAnyOrderElementsOf(allSpecies(Set.of()));
        assertThat(subjects(VertebrateActivityTestEntitySource.class))
                .containsExactlyInAnyOrderElementsOf(allSpecies(ACTIVITY_NOT_KNOWN));
    }

    @Test
    void birdFactsAreAboutBirds_andReptileFactsAboutReptiles() {
        assertThat(nte.getNamed(BirdNestingTestEntitySource.class).entityStream())
                .hasSize(16)
                .allSatisfy(fact -> assertThat(group(fact)).isEqualTo(VertebrateGroup.BIRD));
        assertThat(nte.getNamed(ReptileBirthTestEntitySource.class).entityStream())
                .hasSize(10)
                .allSatisfy(fact -> assertThat(group(fact)).isEqualTo(VertebrateGroup.REPTILE));
        assertThat(nte.getNamed(ReptileVenomTestEntitySource.class).entityStream())
                .allSatisfy(fact -> assertThat(group(fact)).isEqualTo(VertebrateGroup.REPTILE));
    }

    @Test
    void venomIsRecordedForEveryReptileButThoseNoGoodSourceSettles_andTheWholeViperFamilyIsDangerous() {
        Map<String, VenomStatus> venom = nte.getNamed(ReptileVenomTestEntitySource.class).entityStream()
                .collect(Collectors.toMap(fact -> fact.subject().value(), ReptileVenom::status));
        Set<String> expected = species(VertebrateGroup.REPTILE).stream()
                .filter(slug -> !VENOM_NOT_KNOWN.contains(slug))
                .collect(Collectors.toSet());

        assertThat(venom.keySet()).containsAll(expected).doesNotContainAnyElementsOf(VENOM_NOT_KNOWN);
        assertThat(venom).containsEntry("viperidae", VenomStatus.DANGEROUS)
                .containsEntry("crotalus-oreganus", VenomStatus.DANGEROUS)
                .containsEntry("thamnophis-sirtalis", VenomStatus.MILD);
    }

    /** The clues join EOL's records to the catalogue by page, so a rank without one can match none of them. */
    @Test
    void everyRankHasAnEolPage() {
        List<String> without = new ArrayList<>();
        without.addAll(withoutAPage(nte.getNamed(VertebrateOrderTestEntitySource.class).entityStream(),
                VertebrateOrder::name, VertebrateOrder::eolPage));
        without.addAll(withoutAPage(nte.getNamed(VertebrateFamilyTestEntitySource.class).entityStream(),
                VertebrateFamily::name, VertebrateFamily::eolPage));
        without.addAll(withoutAPage(nte.getNamed(VertebrateGenusTestEntitySource.class).entityStream(),
                VertebrateGenus::name, VertebrateGenus::eolPage));
        without.addAll(withoutAPage(nte.getNamed(VertebrateSpeciesTestEntitySource.class).entityStream(),
                VertebrateSpecies::name, VertebrateSpecies::eolPage));

        assertThat(without).as("catalogued ranks without an EOL page").isEmpty();
    }

    private VertebrateGroup group(VertebrateFact<?> fact) {
        return groupOf.get(orderOf.get(fact.subject()));
    }

    private Set<String> species(VertebrateGroup group) {
        return orderOf.entrySet().stream()
                .filter(entry -> entry.getKey() instanceof VertebrateSpeciesName)
                .filter(entry -> groupOf.get(entry.getValue()) == group)
                .map(entry -> entry.getKey().value())
                .collect(Collectors.toSet());
    }

    private Set<String> allSpecies(Set<String> without) {
        return orderOf.keySet().stream()
                .filter(VertebrateSpeciesName.class::isInstance)
                .map(VertebrateRankName::value)
                .filter(slug -> !without.contains(slug))
                .collect(Collectors.toSet());
    }

    private <F extends VertebrateFact<?>> List<String> subjects(Class<? extends TestEntitySource<?, F>> source) {
        return nte.getNamed(source).entityStream()
                .map(fact -> fact.subject().value())
                .toList();
    }

    private static <RANK> List<String> withoutAPage(Stream<RANK> ranks, Function<RANK, EntityName> name,
                                                    Function<RANK, EolPageId> page) {
        return ranks.filter(rank -> page.apply(rank) == null)
                .map(rank -> NamedValues.value(name.apply(rank)))
                .toList();
    }
}
