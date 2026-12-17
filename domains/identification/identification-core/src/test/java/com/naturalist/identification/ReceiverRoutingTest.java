package com.naturalist.identification;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolFinding;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReceiverRoutingTest {

    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);

    private record FakeDomain(String value) implements DomainId {
    }

    private record FakeReceiver(String domainSlug, String anchor, Set<String> anchorAliases)
            implements IdentificationReceiver<Object> {

        @Override
        public DomainId domain() {
            return new FakeDomain(domainSlug);
        }

        @Override
        public String expertWord() {
            return "expert";
        }

        @Override
        public Optional<ReceiverExtras> extras() {
            return Optional.empty();
        }

        @Override
        public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
            return Optional.empty();
        }

        @Override
        public Object prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
            return new Object();
        }

        @Override
        public Optional<EntityRef> catalogued(EolPlacement placement) {
            return Optional.empty();
        }

        @Override
        public Object prepare(PagePlacement page, Runnable beforeModelCall) {
            throw new UnsupportedOperationException();
        }

        @Override
        public OnlineSource pageCitation(EntityRef landed, EolPlacement placement) {
            throw new UnsupportedOperationException();
        }

        @Override
        public EntityRef commit(Object prepared) {
            throw new UnsupportedOperationException();
        }
    }

    private static final IdentificationReceiver<?> INSECTS = new FakeReceiver("insects", "Insecta", Set.of("Insecta"));
    private static final IdentificationReceiver<?> ARACHNIDS =
            new FakeReceiver("arachnids", "Arachnida", Set.of("Arachnida"));
    private static final IdentificationReceiver<?> PLANTS =
            new FakeReceiver("plants", "Archaeplastida", Set.of("Plantae", "Archaeplastida"));
    private static final List<IdentificationReceiver<?>> RECEIVERS = List.of(INSECTS, ARACHNIDS, PLANTS);

    private static EolTaxon taxon(int id, String canonicalName) {
        return new EolTaxon(EolTaxonName.fromTaxonId("EOL-%012d".formatted(id)), null, canonicalName,
                canonicalName, null, null, EolPageId.of("1"), null, PROVENANCE);
    }

    private static EolPlacement placementThrough(String... canonicalNames) {
        List<EolTaxon> taxa = new ArrayList<>();
        for (int i = 0; i < canonicalNames.length; i++) {
            taxa.add(taxon(i + 1, canonicalNames[i]));
        }
        return new EolPlacement(taxa.getLast(), EolLineage.of(taxa), List.of(), EolReleaseName.of("dh-3-2"));
    }

    private static ProposedAnswer proposing(String kingdom, String className) {
        return new ProposedAnswer(new EolProposedLineage(kingdom, className, "Araneae", null, null, null),
                "ORDER", "x", new Description("p", "e", "s", "u"), List.of(), 0.9, "e", List.of(), null, null, null, Map.of());
    }

    @Test
    void route_spiderLineage_toArachnids() {
        EolPlacement placement = placementThrough("Animalia", "Arachnida", "Araneae");

        assertThat(ReceiverRouting.route(proposing("Animalia", "Arachnida"), placement, RECEIVERS))
                .containsSame(ARACHNIDS);
    }

    @Test
    void route_birdLineage_toNone() {
        EolPlacement placement = placementThrough("Animalia", "Aves", "Passeriformes");

        assertThat(ReceiverRouting.route(proposing("Animalia", "Aves"), placement, RECEIVERS)).isEmpty();
    }

    @Test
    void route_noPlacement_byModelKingdomAlias() {
        assertThat(ReceiverRouting.route(proposing("Plantae", null), null, RECEIVERS)).containsSame(PLANTS);
    }

    @Test
    void route_noPlacement_byModelClassAlias() {
        assertThat(ReceiverRouting.route(proposing("Animalia", "Insecta"), null, RECEIVERS)).containsSame(INSECTS);
    }

    @Test
    void route_noPlacement_unknownGroup_toNone() {
        assertThat(ReceiverRouting.route(proposing("Fungi", null), null, RECEIVERS)).isEmpty();
    }

    @Test
    void route_twoReceiversSameAnchor_throws() {
        IdentificationReceiver<?> twin = new FakeReceiver("insects-twin", "Insecta", Set.of("Insecta"));
        EolPlacement placement = placementThrough("Animalia", "Insecta", "Hymenoptera");

        assertThatThrownBy(() -> ReceiverRouting.route(proposing("Animalia", "Insecta"), placement,
                List.of(INSECTS, twin)))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void routeByPage_insectLineage_isInsects() {
        EolPlacement placement = placementThrough("Animalia", "Insecta", "Hymenoptera", "Polistes aurifer");

        assertThat(ReceiverRouting.route(placement, RECEIVERS)).containsSame(INSECTS);
    }

    @Test
    void routeByPage_noAnchor_isEmpty() {
        EolPlacement placement = placementThrough("Fungi", "Basidiomycota", "Agaricus");

        assertThat(ReceiverRouting.route(placement, RECEIVERS)).isEmpty();
    }

    @Test
    void routeByPage_unplaced_isRefused() {
        EolPlacement unplaced = new EolPlacement(null, null, List.of(), EolReleaseName.of("dh-3-2"));

        assertThatThrownBy(() -> ReceiverRouting.route(unplaced, RECEIVERS))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("placement");
    }

    @Test
    void classDisagrees_spiderCalledInsect_true() {
        EolPlacement placement = new EolPlacement(taxon(3, "Araneae"),
                EolLineage.of(List.of(taxon(1, "Animalia"), taxon(2, "Arachnida"), taxon(3, "Araneae"))),
                List.of(new EolFinding(EolRank.of("class"), "Insecta", EolFinding.Kind.DISAGREES,
                        EolTaxonName.fromTaxonId("EOL-000000000002"))),
                EolReleaseName.of("dh-3-2"));

        assertThat(ReceiverRouting.classDisagrees(placement)).isTrue();
    }

    @Test
    void classDisagrees_noPlacementOrAcceptedClass_false() {
        EolPlacement placement = new EolPlacement(taxon(2, "Arachnida"),
                EolLineage.of(List.of(taxon(1, "Animalia"), taxon(2, "Arachnida"))),
                List.of(new EolFinding(EolRank.of("class"), "Arachnida", EolFinding.Kind.ACCEPTED,
                        EolTaxonName.fromTaxonId("EOL-000000000002"))),
                EolReleaseName.of("dh-3-2"));

        assertThat(ReceiverRouting.classDisagrees(null)).isFalse();
        assertThat(ReceiverRouting.classDisagrees(placement)).isFalse();
    }

    private static EolPlacement disagreeingAt(String rank) {
        return new EolPlacement(taxon(2, "Arachnida"),
                EolLineage.of(List.of(taxon(1, "Animalia"), taxon(2, "Arachnida"))),
                List.of(new EolFinding(EolRank.of(rank), "Wrong", EolFinding.Kind.DISAGREES,
                        EolTaxonName.fromTaxonId("EOL-000000000002"))),
                EolReleaseName.of("dh-3-2"));
    }

    @Test
    void route_unplacedPlacement_fallsBackToModelAliases() {
        EolPlacement unplaced = new EolPlacement(null, null, List.of(), EolReleaseName.of("dh-3-2"));

        assertThat(unplaced.isPlaced()).isFalse();
        assertThat(ReceiverRouting.route(proposing("Plantae", null), unplaced, RECEIVERS)).containsSame(PLANTS);
    }

    @Test
    void classDisagrees_kingdomFinding_true() {
        assertThat(ReceiverRouting.classDisagrees(disagreeingAt("kingdom"))).isTrue();
    }

    @Test
    void classDisagrees_orderFinding_false() {
        assertThat(ReceiverRouting.classDisagrees(disagreeingAt("order"))).isFalse();
    }
}
