package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.plants.management.PlantProgramName;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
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
    @Wired
    EcologyRecordingSharedPhotoReceivers receivers;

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
        EcologyParticipantQueryImpl query = new EcologyParticipantQueryImpl(catalog, storing("insects"),
                nte.get(EcologySharedPhotoReceivers.class));

        assertThat(query.search("bee", 10)).extracting(ParticipantCandidate::ref)
                .containsExactlyInAnyOrder(HONEY_BEE, EASTERN_HONEY_BEE, GIANT_HONEY_BEE);
    }

    /** A codec that answers by domain, as the app's does: it knows nothing of a name's rank until asked for it. */
    private ParticipantRefCodec storing(String... domains) {
        Set<String> stored = Set.of(domains);
        return new ParticipantRefCodec() {
            @Override
            public boolean supports(EntityRef ref) {
                return stored.contains(ref.domain().value());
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
    }

    @Test
    void canBeSighted_anOrganismAtAnyRank_cataloguedOrNot() {
        assertThat(participants.canBeSighted(HONEY_BEE)).isTrue();
        assertThat(participants.canBeSighted(new EntityRef(new InsectsDomain(), InsectGenusName.of("apis")))).isTrue();
        assertThat(participants.canBeSighted(
                new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aesculus-californica")))).isTrue();
    }

    @Test
    void canBeSighted_whatIsNoOrganism_cannot() {
        EcologyParticipantQueryImpl query = new EcologyParticipantQueryImpl(catalog,
                storing("insects", "plants", "chemistry"), nte.get(EcologySharedPhotoReceivers.class));

        assertThat(query.canBeSighted(HONEY_BEE)).isTrue();
        assertThat(query.canBeSighted(new EntityRef(() -> "chemistry", CompoundName.of("thymol")))).isFalse();
        assertThat(query.canBeSighted(new EntityRef(() -> "chemistry", ProductName.of("apiguard")))).isFalse();
        assertThat(query.canBeSighted(
                new EntityRef(new PlantsDomain(), PlantProgramName.of("pipevine-larval-monitoring")))).isFalse();
    }

    @Test
    void canBeSighted_anOrganismOfADomainTheJournalCannotStore_cannot() {
        EcologyParticipantQueryImpl query = new EcologyParticipantQueryImpl(catalog, storing("insects"),
                nte.get(EcologySharedPhotoReceivers.class));

        assertThat(query.canBeSighted(BEE_BALM)).isFalse();
    }

    @Test
    void canBeSighted_aBrokenReference_isCountedAndCannot() {
        assertThat(participants.canBeSighted(null)).isFalse();

        assertThat(nte.counts().violations("EcologyParticipantQueryImpl.canBeSighted.ref")).hasSize(1);
    }

    @Test
    void ancestors_nearestFirst_oneReadPerDomain() {
        EntityRef apis = new EntityRef(new InsectsDomain(), InsectGenusName.of("apis"));
        EntityRef apidae = new EntityRef(new InsectsDomain(), InsectFamilyName.of("apidae"));
        EntityRef monarda = new EntityRef(new PlantsDomain(), PlantGenusName.of("monarda"));
        receivers.listAncestors(HONEY_BEE, List.of(apis, apidae));
        receivers.listAncestors(EASTERN_HONEY_BEE, List.of(apis, apidae));
        receivers.listAncestors(BEE_BALM, List.of(monarda));

        Map<EntityRef, List<EntityRef>> ancestors =
                participants.ancestors(Set.of(HONEY_BEE, EASTERN_HONEY_BEE, GIANT_HONEY_BEE, BEE_BALM));

        assertThat(ancestors).containsEntry(HONEY_BEE, List.of(apis, apidae))
                .containsEntry(EASTERN_HONEY_BEE, List.of(apis, apidae))
                .containsEntry(BEE_BALM, List.of(monarda))
                .containsEntry(GIANT_HONEY_BEE, List.of());
        assertThat(receivers.ancestorReads()).isEqualTo(2);
    }

    @Test
    void ancestors_receiverThatListsNoneForAParticipant_answersNoneAndCountsIt() {
        receivers.listAncestors(HONEY_BEE, null);

        assertThat(participants.ancestors(Set.of(HONEY_BEE))).containsExactly(Map.entry(HONEY_BEE, List.of()));

        assertThat(nte.counts().violations("EcologyParticipantQueryImpl.ancestors.ancestors")).hasSize(1);
    }

    @Test
    void ancestors_noParticipants_readsNothing() {
        assertThat(participants.ancestors(Set.of())).isEmpty();
        assertThat(receivers.ancestorReads()).isZero();
    }

    private static CatalogContribution contribution(DomainId domain, EntityRef... refs) {
        return new CatalogContribution() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Stream<SearchEntry> searchEntries() {
                return Stream.of(refs).map(ref -> new SearchEntry(ref, Stream.of(ref.displayLabel(), "bee")));
            }
        };
    }

    @Test
    void sharedPhotoReceivers_forNoDomain_answersNoneAndCountsIt() {
        assertThat(nte.get(EcologySharedPhotoReceivers.class).forDomain(null)).isNull();

        assertThat(nte.counts().violations("EcologySharedPhotoReceivers.forDomain.domain")).hasSize(1);
    }
}
