package com.naturalist.library;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.vertebrates.VertebrateFamilyTestEntitySource;
import com.naturalist.vertebrates.VertebrateGenusTestEntitySource;
import com.naturalist.vertebrates.VertebrateOrderTestEntitySource;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.vertebrates.VertebrateSpeciesTestEntitySource;
import com.naturalist.vertebrates.VertebratesDomain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Every vertebrate in the seed catalogue says where what we know of it comes from. */
class VertebrateSourcesSeedDataTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void everySeededRankHasASource_andNoSourceIsAboutARankThatIsNotSeeded() {
        Set<EntityName> seeded = Stream.of(
                VertebrateOrderTestEntitySource.class,
                VertebrateFamilyTestEntitySource.class,
                VertebrateGenusTestEntitySource.class,
                VertebrateSpeciesTestEntitySource.class)
                .flatMap(source -> nte.getNamed(source).entityStream())
                .map(rank -> (EntityName) rank.name())
                .collect(Collectors.toSet());

        assertThat(sourcesPerRank().keySet()).containsExactlyInAnyOrderElementsOf(seeded);
    }

    @Test
    void aSpeciesNamesASourceForItsFacts_besidesTheOneForItsPlaceOnTheTree() {
        assertThat(sourcesPerRank().entrySet().stream()
                .filter(entry -> entry.getKey() instanceof VertebrateSpeciesName))
                .hasSize(26)
                .allSatisfy(entry -> assertThat(entry.getValue()).isGreaterThanOrEqualTo(2L));
    }

    private Map<EntityName, Long> sourcesPerRank() {
        return nte.getNamed(CitationAssociationTestEntitySource.class).entityStream()
                .filter(association -> association.subject().domain().equals(new VertebratesDomain()))
                .collect(Collectors.groupingBy(
                        association -> association.subject().name(), Collectors.counting()));
    }
}
