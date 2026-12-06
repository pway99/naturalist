package com.naturalist.clades;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;

import static org.assertj.core.api.Assertions.assertThat;

class CladeTest {

    private static final List<Clade> ALL = List.of(
            new Animalia(),
            new Anthophila(),
            new Apoidea(),
            new Arachnida(),
            new Arthropoda(),
            new Blattodea(),
            new DrosophilaSensuStricto(),
            new Drosophilinae(),
            new Eukaryota(),
            new Hemiptera(),
            new Holometabola(),
            new Insecta(),
            new Lepidoptera(),
            new Papilionidae(),
            new Papilionoidea(),
            new Sophophora(),
            new Termitoidae(),
            new Troidini(),
            // Plant lineage
            new Plantae(),
            new Angiosperms(),
            new Magnoliids(),
            new Monocots(),
            new Commelinids(),
            new Eudicots(),
            new Superrosids(),
            new Rosids(),
            new Fabids(),
            new Malvids(),
            new Superasterids(),
            new Asterids(),
            new Lamiids(),
            new Campanulids());

    @Test
    void everyPermitHasANonBlankSlug() {
        assertThat(ALL)
                .extracting(Clade::slug)
                .allMatch(StringUtils::isNotBlank);
    }

    @Test
    void slugsAreUniqueAcrossPermits() {
        Set<String> slugs = ALL.stream().map(Clade::slug).collect(java.util.stream.Collectors.toSet());
        assertThat(slugs).hasSize(ALL.size());
    }

    @Test
    void everyPermitHasANonBlankDisplayName() {
        assertThat(ALL)
                .extracting(Clade::displayName)
                .allMatch(StringUtils::isNotBlank);
    }

    @Test
    void everyPermitHasAFourLevelDescription() {
        assertThat(ALL).allSatisfy(c -> {
            assertThat(c.description().preschool()).as(c.slug() + ".preschool").isNotBlank();
            assertThat(c.description().elementary()).as(c.slug() + ".elementary").isNotBlank();
            assertThat(c.description().secondary()).as(c.slug() + ".secondary").isNotBlank();
            assertThat(c.description().university()).as(c.slug() + ".university").isNotBlank();
        });
    }

    @Test
    void onlyEukaryotaHasEmptyParent() {
        assertThat(new Eukaryota().parent()).isEmpty();
        ALL.stream()
                .filter(c -> !(c instanceof Eukaryota))
                .forEach(c -> assertThat(c.parent()).as(c.slug() + ".parent").isPresent());
    }

    @Test
    void parentChainResolvesFromTroidiniToEukaryota() {
        assertThat(new Troidini().parent()).contains(new Papilionidae());
        assertThat(new Papilionidae().parent()).contains(new Papilionoidea());
        assertThat(new Papilionoidea().parent()).contains(new Lepidoptera());
        assertThat(new Lepidoptera().parent()).contains(new Holometabola());
        assertThat(new Holometabola().parent()).contains(new Insecta());
        assertThat(new Insecta().parent()).contains(new Arthropoda());
        assertThat(new Arthropoda().parent()).contains(new Animalia());
        assertThat(new Animalia().parent()).contains(new Eukaryota());
        assertThat(new Eukaryota().parent()).isEmpty();
    }

    @Test
    void arachnidaResolvesBySlugAndChainsToEukaryota() {
        assertThat(Clade.of("arachnida")).isEqualTo(new Arachnida());
        assertThat(new Arachnida().displayName()).isEqualTo("Arachnida");
        assertThat(new Arachnida().parent()).contains(new Arthropoda());
        assertThat(CladeTraversal.ancestry(new Arachnida()))
                .containsExactly(new Arachnida(), new Arthropoda(), new Animalia(), new Eukaryota());
    }

    @Test
    void parentChainResolvesFromFabidsToEukaryota() {
        // Deepest plant path — through the rosid nodes — joins the shared
        // tree at Eukaryota via Plantae. Every node above an order is rank-free.
        assertThat(new Fabids().parent()).contains(new Rosids());
        assertThat(new Rosids().parent()).contains(new Superrosids());
        assertThat(new Superrosids().parent()).contains(new Eudicots());
        assertThat(new Eudicots().parent()).contains(new Angiosperms());
        assertThat(new Angiosperms().parent()).contains(new Plantae());
        assertThat(new Plantae().parent()).contains(new Eukaryota());
        assertThat(new Eukaryota().parent()).isEmpty();
    }

    @Test
    void plantAndAnimalLineagesMeetAtEukaryota() {
        assertThat(new Plantae().parent()).contains(new Eukaryota());
        assertThat(new Animalia().parent()).contains(new Eukaryota());
    }

    @Test
    void hemipteraSitsAsADirectChildOfInsecta() {
        // Hemiptera (true bugs) is a hemimetabolous order — a sibling of
        // Holometabola under Insecta, not a descendant of it. Skips
        // intermediate Paraneoptera node since no consumer needs it yet.
        assertThat(new Hemiptera().parent()).contains(new Insecta());
    }

    @Test
    void ofResolvesEverySlugToItsPermit() {
        for (Clade c : ALL) {
            assertThat(Clade.of(c.slug())).isEqualTo(c);
        }
    }

    @Test
    void ofAnswersNullForUnknownSlugs() {
        assertThat(Clade.of("not-a-real-clade")).isNull();
        assertThat(Clade.of(null)).isNull();
    }

    @Test
    void jsonRoundtripPreservesIdentity() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        for (Clade c : ALL) {
            String json = mapper.writeValueAsString(c);
            assertThat(json).as(c.slug() + ".json").isEqualTo("\"" + c.slug() + "\"");
            Clade decoded = mapper.readValue(json, Clade.class);
            assertThat(decoded).isEqualTo(c);
        }
    }

    @Test
    void recordsWithSameSlugAreEqual() {
        assertThat(new Holometabola()).isEqualTo(new Holometabola());
        assertThat(new Holometabola()).isNotEqualTo(new Lepidoptera());
    }
}
