package com.naturalist.console.graph;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.RelationshipNode;
import com.naturalist.catalog.SightingLinker;
import com.naturalist.ecology.journal.InteractionKind;
import com.naturalist.ecology.journal.PairSeen;
import com.naturalist.ecology.journal.ParticipantSeen;
import com.naturalist.ecology.journal.ZoneSightings;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.only;

/**
 * The home graph scoped to one zone: the viewer's own sightings there laid over the catalogue's neighbourhood of the
 * focus. Every node carries how many of the viewer's sightings in the zone it took part in (0 when none); every link
 * carries how many recorded an interaction between its two ends. A pair seen with the focus that the catalogue does
 * not link is added as a "seen here" link, its far end added as a node when the neighbourhood lacks it. Pure: the
 * reads are the caller's.
 */
public final class ZoneOverlay {

    private static final Observer observer = Observer.forClass(ZoneOverlay.class);

    /** The label of a link the viewer saw that the catalogue lacks. */
    public static final String SEEN_HERE = "seen here";

    private ZoneOverlay() {
    }

    /**
     * The sightings with every participant and pair the overlay can draw; a broken one is counted at WARN and left
     * out, so the rest still draws.
     */
    public static ZoneSightings usable(ZoneSightings seen) {
        MethodObserver methodObserver = observer.forMethod("usable");
        methodObserver.arguments(i -> i
                .readModel(seen, "seen", only(ZoneSightings::zone))
                .whenNotNull(seen, s -> s
                        .notNull(seen.participants(), "participants")
                        .notNull(seen.pairs(), "pairs")))
                .throwWhenInvalid();
        List<ParticipantSeen> participants = seen.participants().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, p) -> s.valueObject(p, "participant")))
                .toList();
        List<PairSeen> pairs = seen.pairs().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, p) -> s.valueObject(p, "pair")))
                .toList();
        return new ZoneSightings(seen.zone(), participants, pairs);
    }

    /** The far ends of the focus's pairs that are not nodes of {@code view}: the entries the caller describes. */
    public static Set<EntityRef> partnersOf(GraphView view, ZoneSightings seen) {
        checkArguments(observer.forMethod("partnersOf"), view, seen);
        Set<String> drawn = view.nodes().stream().map(GraphView.Node::id).collect(Collectors.toSet());
        Set<EntityRef> partners = new LinkedHashSet<>();
        for (PairSeen pair : seen.pairs()) {
            EntityRef far = farEnd(pair, view.focus());
            if (far != null && !drawn.contains(RelationshipNode.idOf(far))) partners.add(far);
        }
        return partners;
    }

    /**
     * {@code view} scoped to {@code zone}. {@code seen} is {@link #usable} sightings; {@code partners} describes the
     * {@link #partnersOf partners} some domain describes, and one it does not is drawn from its slug.
     */
    public static GraphView apply(GraphView view, GraphView.Zone zone, ZoneSightings seen,
                                  Map<EntityRef, NodeSummary> partners, EntityRefLinker linker,
                                  SightingLinker sightings) {
        MethodObserver methodObserver = observer.forMethod("apply");
        methodObserver.arguments(i -> i
                .notNull(zone, "zone")
                .notNull(partners, "partners")
                .notNull(linker, "linker")
                .notNull(sightings, "sightings"))
                .throwWhenInvalid();
        checkArguments(methodObserver, view, seen);
        // a summary that breaks its own rules is counted and left out: its node is drawn from its slug
        Map<EntityRef, NodeSummary> described = partners.entrySet().stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, partner) -> i
                        .valueObject(partner.getKey(), "partner.ref")
                        .valueObject(partner.getValue(), "partner.summary")))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Map<String, Integer> seenHere = new HashMap<>();
        seen.participants().forEach(p -> seenHere.put(RelationshipNode.idOf(p.ref()), p.sightings()));
        Map<List<String>, Integer> pairSightings = new HashMap<>();
        seen.pairs().forEach(pair -> pairSightings.put(
                key(RelationshipNode.idOf(pair.first()), RelationshipNode.idOf(pair.second())), pair.sightings()));

        Set<String> drawn = new HashSet<>();
        List<GraphView.Node> nodes = new ArrayList<>();
        view.nodes().forEach(node -> {
            drawn.add(node.id());
            nodes.add(node.withSeenHere(seenHere.getOrDefault(node.id(), 0)));
        });
        Set<List<String>> linked = new HashSet<>();
        List<GraphView.Link> links = new ArrayList<>();
        view.links().forEach(link -> {
            List<String> key = key(link.from(), link.to());
            linked.add(key);
            links.add(link.withSeen(pairSightings.getOrDefault(key, 0)));
        });

        for (PairSeen pair : seen.pairs()) {
            EntityRef far = farEnd(pair, view.focus());
            if (far == null) continue;
            String farId = RelationshipNode.idOf(far);
            if (drawn.add(farId)) {
                nodes.add(GraphView.nodeOf(far, described.get(far), linker, sightings)
                        .withSeenHere(seenHere.getOrDefault(farId, pair.sightings())));
            }
            if (linked.add(key(view.focus(), farId))) {
                links.add(new GraphView.Link(view.focus(), farId, SEEN_HERE, why(pair.kinds()), null,
                        pair.sightings()));
            }
        }
        return new GraphView(view.focus(), List.copyOf(nodes), List.copyOf(links), zone);
    }

    /**
     * What the viewer saw between the two, each kind's phrase with its sightings, most first ("collecting nectar from
     * ×2, eating ×1"). A count reads the same at every depth, so every level carries it.
     */
    private static Description why(Map<InteractionKind, Integer> kinds) {
        String text = kinds.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                .sorted(Map.Entry.<InteractionKind, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> entry.getKey().label() + " ×" + entry.getValue())
                .collect(Collectors.joining(", "));
        return new Description(text, text, text, text);
    }

    private static void checkArguments(MethodObserver methodObserver, GraphView view, ZoneSightings seen) {
        methodObserver.arguments(i -> i
                .notNull(view, "view")
                .whenNotNull(view, v -> v
                        .notNull(view.focus(), "focus")
                        .notNull(view.nodes(), "nodes")
                        .notNull(view.links(), "links"))
                .readModel(seen, "seen", only(ZoneSightings::participants, ZoneSightings::pairs)))
                .throwWhenInvalid();
    }

    /** The pair's other end when one end is the focus, else null. */
    private static @Nullable EntityRef farEnd(PairSeen pair, String focus) {
        if (RelationshipNode.idOf(pair.first()).equals(focus)) return pair.second();
        if (RelationshipNode.idOf(pair.second()).equals(focus)) return pair.first();
        return null;
    }

    /** An unordered pair of node ids. */
    private static List<String> key(String one, String other) {
        return one.compareTo(other) <= 0 ? List.of(one, other) : List.of(other, one);
    }
}
