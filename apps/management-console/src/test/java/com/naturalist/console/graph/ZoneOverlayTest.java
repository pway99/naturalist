package com.naturalist.console.graph;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityKind;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphNode;
import com.naturalist.catalog.GraphNodeCollection;
import com.naturalist.catalog.Neighbourhood;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.RelationCollection;
import com.naturalist.catalog.RelationshipView;
import com.naturalist.catalog.SightingLinker;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.InteractionKind;
import com.naturalist.ecology.journal.PairSeen;
import com.naturalist.ecology.journal.ParticipantSeen;
import com.naturalist.ecology.journal.ZoneSightings;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link ZoneOverlay#apply}: what a zone's sightings add to a drawn graph. */
class ZoneOverlayTest {

    private static final EntityRefLinker LINKER = ref -> "/somewhere";
    private static final SightingLinker SIGHTINGS = (ref, label, known) -> "/seen?" + NamedValues.value(label) + "&known=" + known;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final EntityRef swallowtail = new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));
    private final EntityRef pipevine = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica"));
    private final EntityRef buckeye = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aesculus-californica"));

    @Test
    void apply_aPartnerWithABrokenSummary_isDrawnFromItsSlug_andTheOthersAsDescribed() {
        GraphView view = GraphView.of(RelationshipView.of(new Neighbourhood(swallowtail,
                GraphNodeCollection.of(List.of(new GraphNode(swallowtail,
                        new NodeSummary(swallowtail, EntityKind.INSECT, DisplayName.of("Pipevine swallowtail"), null, null, true, null)))),
                RelationCollection.of(List.of()), true), LINKER, SIGHTINGS));
        ZoneSightings seen = new ZoneSightings(ZoneId.create(),
                List.of(new ParticipantSeen(swallowtail, 2), new ParticipantSeen(pipevine, 1), new ParticipantSeen(buckeye, 1)),
                List.of(new PairSeen(swallowtail, pipevine, Map.of(InteractionKind.NECTAR_FROM, 1), 1),
                        new PairSeen(swallowtail, buckeye, Map.of(InteractionKind.NECTAR_FROM, 1), 1)));

        GraphView scoped = ZoneOverlay.apply(view, new GraphView.Zone("zone", "Backyard"), seen, Map.of(
                pipevine, new NodeSummary(pipevine, EntityKind.PLANT, DisplayName.of("California pipevine"), null, null, true, null),
                buckeye, new NodeSummary(buckeye, EntityKind.PLANT, null, null, null, true, null)), LINKER, SIGHTINGS);

        assertThat(scoped.node("plants/aristolochia-californica").label()).isEqualTo(DisplayName.of("California pipevine"));
        assertThat(scoped.node("plants/aesculus-californica").label()).isEqualTo(DisplayName.of("Aesculus californica"));
        assertThat(scoped.node("plants/aesculus-californica").known()).isFalse();
        assertThat(scoped.nodes()).extracting(GraphView.Node::sightingUrl).containsExactly(
                "/seen?Pipevine swallowtail&known=true", "/seen?California pipevine&known=true",
                "/seen?Aesculus californica&known=false");
        assertThat(counts.violations("ZoneOverlay.apply.partner.summary.label")).hasSize(1);
    }
}
