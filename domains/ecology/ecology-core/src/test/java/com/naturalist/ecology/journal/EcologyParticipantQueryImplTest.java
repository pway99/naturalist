package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyParticipantQueryImplTest {

    private static final EntityRef HONEY_BEE = new EntityRef(new InsectsDomain(), InsectSpeciesName.of("apis-mellifera"));
    private static final EntityRef EASTERN_HONEY_BEE =
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("apis-cerana"));
    private static final EntityRef GIANT_HONEY_BEE =
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("apis-dorsata"));
    /** A plant indexed under "bee" too, as bee balm would be. */
    private static final EntityRef BEE_BALM = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("monarda-didyma"));

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Catalog catalog = CatalogAssembly.from(List.of(
            contribution(new InsectsDomain(), HONEY_BEE, EASTERN_HONEY_BEE, GIANT_HONEY_BEE),
            contribution(new PlantsDomain(), BEE_BALM)));
    @Wired
    ParticipantQuery participants;
    @Wired
    ParticipantRefCodec codec;

    @Test
    void search_blankTerm_throwsInvariantViolationException() {
        assertThatThrownBy(() -> participants.search(" ", 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("term");
    }

    @Test
    void search_nullTerm_throwsInvariantViolationException() {
        assertThatThrownBy(() -> participants.search(null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("term");
    }

    @Test
    void search_limitBelowOne_throwsInvariantViolationException() {
        assertThatThrownBy(() -> participants.search("bee", 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void search_limitOverTheCap_throwsInvariantViolationException() {
        assertThatThrownBy(() -> participants.search("bee", ParticipantQuery.MAX_LIMIT + 1))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void search_answersEveryMatchingOrganism_withItsStoredRank() {
        List<ParticipantCandidate> found = participants.search("bee", 10);

        assertThat(found).extracting(ParticipantCandidate::ref)
                .containsExactlyInAnyOrder(HONEY_BEE, EASTERN_HONEY_BEE, GIANT_HONEY_BEE, BEE_BALM);
        assertThat(found).extracting(ParticipantCandidate::rank).containsOnly("SPECIES");
    }

    @Test
    void search_isCappedAtTheLimit() {
        assertThat(participants.search("bee", 2)).hasSize(2);
    }

    @Test
    void search_dropsADomainTheCodecDoesNotSupport() {
        ParticipantRefCodec insectsOnly = new ParticipantRefCodec() {
            @Override
            public boolean supports(EntityRef ref) {
                return ref.domain().value().equals("insects");
            }

            @Override
            public String rankOf(EntityRef ref) {
                return codec.rankOf(ref);
            }

            @Override
            public @Nullable EntityRef resolve(String domain, String rank, String name) {
                return codec.resolve(domain, rank, name);
            }
        };
        EcologyParticipantQueryImpl query = new EcologyParticipantQueryImpl(catalog, insectsOnly);

        assertThat(query.search("bee", 10)).extracting(ParticipantCandidate::ref)
                .containsExactlyInAnyOrder(HONEY_BEE, EASTERN_HONEY_BEE, GIANT_HONEY_BEE);
    }

    private static CatalogContribution contribution(DomainId domain, EntityRef... refs) {
        return new CatalogContribution() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Stream<SearchableEntity> searchableEntities() {
                return Stream.of(refs).map(ref -> new SearchableEntity(ref, Stream.of(ref.displayLabel(), "bee")));
            }
        };
    }
}
