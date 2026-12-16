package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphNode;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.catalog.Surroundings;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.console.NetworkSides.NetworkSide;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A zone's plant–visitor network as the page draws it: the viewer's plants and visitors in two columns, a line for each
 * pair they have seen interact there, the catalogue's links between those nodes, and the catalogue's neighbours not
 * seen here yet. An edge-only view record, built by {@link #of} with no I/O: every read happens in the controller.
 *
 * @param plants         every plant seen here, by sightings then label; the first {@value #BOARD_LIMIT} (all when
 *                       showing all) are {@code onBoard}
 * @param visitors       every visitor seen here, ordered and marked the same way
 * @param lines          every pair seen here between plants and visitors, {@code drawn} when both ends are on the
 *                       board, then the catalogue's drawn lines
 * @param notSeenHereYet catalogue neighbours of board nodes not seen in this zone, at most {@value #PER_NODE} per
 *                       board node and {@value #TOTAL} in all, those with a why first; only organisms the catalogue
 *                       describes as a plant or a visitor, never a garden program or a compound
 * @param alsoSuggested  the catalogue neighbours beyond those caps
 * @param alsoRecorded   participants that are neither plants nor visitors (a compound, a soil), never on the board
 * @param hiddenPlants   plants seen here but left off the board by the cap
 * @param hiddenVisitors visitors seen here but left off the board by the cap
 */
public record ZoneNetwork(List<Node> plants, List<Node> visitors, List<Line> lines, List<Node> notSeenHereYet,
                          List<Node> alsoSuggested, List<Node> alsoRecorded, Integer hiddenPlants,
                          Integer hiddenVisitors) {

    static final int BOARD_LIMIT = 20;
    static final int PER_NODE = 3;
    static final int TOTAL = 12;

    private static final Observer observer = Observer.forClass(ZoneNetwork.class);

    private static final Comparator<Node> NODE_ORDER = Comparator
            .comparing(Node::sightings, Comparator.reverseOrder())
            .thenComparing(Node::label, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Node::id);

    /**
     * @param id        {@code domain/slug}, the home graph's node id
     * @param sightings the viewer's sightings in the zone it took part in; 0 for one not seen here yet
     * @param known     whether some domain describes the entry; an unknown one is drawn dashed, labelled from its ref
     * @param url       its detail page, or null when unknown
     * @param side      the column its domain draws in
     * @param onBoard   drawn on the board: a plant or visitor within the cap, or a neighbour not seen here yet; false
     *                  for one hidden by the cap and for a further suggestion
     * @param focusable the home graph can centre on it, as its domain says; false for an entry no domain describes
     */
    public record Node(String id, String label, @Nullable String scientificName, Integer sightings, boolean known,
                       @Nullable String url, NetworkSide side, boolean onBoard, boolean focusable) {

        private Node placed(boolean onBoard) {
            return new Node(id, label, scientificName, sightings, known, url, side, onBoard, focusable);
        }
    }

    /** Where a line comes from: the viewer's sightings, the catalogue, or the catalogue by way of a genus or family. */
    public enum Source {
        SEEN, CATALOGUE, INHERITED
    }

    /**
     * @param sightings the sightings behind a SEEN line; 0 for a catalogue line
     * @param kinds     per interaction kind's phrase, the sightings that recorded it, most first; empty for a catalogue
     *                  line
     * @param why       the catalogue's why, when it gives one
     * @param inherited the label of the genus or family an INHERITED line comes from
     * @param arc       both ends in the same column
     * @param drawn     both ends on the board; a seen pair with an end hidden by the cap is listed, not drawn
     * @param label     the catalogue relation's label; null for a SEEN line
     */
    public record Line(String from, String to, Source source, Integer sightings, Map<String, Integer> kinds,
                       @Nullable Description why, @Nullable String inherited, boolean arc, boolean drawn,
                       @Nullable String label) {
    }

    /**
     * Assembles the network. A broken participant, pair, node or relation is counted at WARN and left out, so the rest
     * still draws; only what the network cannot be built without throws.
     *
     * @param summaries the participants' summaries, described in one call by the controller
     * @param showAll   every plant and visitor seen, not only the top {@value #BOARD_LIMIT} of each
     */
    public static ZoneNetwork of(ZoneSightings seen, Surroundings catalogue, Map<EntityRef, NodeSummary> summaries,
                                 EntityRefLinker linker, boolean showAll) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .notNull(seen, "seen")
                .whenNotNull(seen, s -> s
                        .notNull(seen.participants(), "participants")
                        .notNull(seen.pairs(), "pairs"))
                .notNull(catalogue, "catalogue")
                .whenNotNull(catalogue, c -> c
                        .notNull(catalogue.nodes(), "nodes")
                        .notNull(catalogue.relations(), "relations"))
                .notNull(summaries, "summaries")
                .notNull(linker, "linker"))
                .throwWhenInvalid();

        Map<EntityRef, NodeSummary> described = new HashMap<>();
        catalogue.nodes().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, node) -> s.valueObject(node, "node")))
                .filter(node -> node.summary() != null)
                .forEach((GraphNode node) -> described.put(node.ref(), node.summary()));
        summaries.entrySet().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, entry) -> s
                        .valueObject(entry.getKey(), "summaryRef")
                        .valueObject(entry.getValue(), "summary")))
                .forEach(entry -> described.put(entry.getKey(), entry.getValue()));

        List<Node> plants = new ArrayList<>();
        List<Node> visitors = new ArrayList<>();
        List<Node> alsoRecorded = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        seen.participants().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, p) -> s.valueObject(p, "participant")))
                .forEach((ParticipantSeen participant) -> {
                    NetworkSide side = NetworkSides.sideOf(participant.ref().domain());
                    Node node = nodeOf(participant.ref(), participant.sightings(), side, false, described, linker);
                    seenIds.add(node.id());
                    switch (side) {
                        case PLANT -> plants.add(node);
                        case VISITOR -> visitors.add(node);
                        case ALSO_RECORDED -> alsoRecorded.add(node);
                    }
                });
        alsoRecorded.sort(NODE_ORDER);
        List<Node> placedPlants = placed(plants, showAll);
        List<Node> placedVisitors = placed(visitors, showAll);

        Map<String, NetworkSide> sideOfSeen = new HashMap<>();
        Map<String, NetworkSide> board = new LinkedHashMap<>();
        for (Node node : concat(placedPlants, placedVisitors)) {
            sideOfSeen.put(node.id(), node.side());
            if (node.onBoard()) board.put(node.id(), node.side());
        }

        List<Line> lines = new ArrayList<>();
        seen.pairs().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, pair) -> s.valueObject(pair, "pair")))
                .forEach((PairSeen pair) -> {
                    String first = idOf(pair.first());
                    String second = idOf(pair.second());
                    if (sideOfSeen.containsKey(first) && sideOfSeen.containsKey(second)) {
                        lines.add(new Line(first, second, Source.SEEN, pair.sightings(), kindsOf(pair.kinds()), null,
                                null, sideOfSeen.get(first) == sideOfSeen.get(second),
                                board.containsKey(first) && board.containsKey(second), null));
                    }
                });

        Map<String, Map<EntityRef, Boolean>> neighboursOf = new LinkedHashMap<>();
        board.keySet().forEach(id -> neighboursOf.put(id, new LinkedHashMap<>()));
        Map<EntityRef, Boolean> withWhy = new LinkedHashMap<>();
        Map<EntityRef, NetworkSide> suggestedSides = new HashMap<>();
        record OffBoard(Relation relation, EntityRef other, boolean arc) {
        }
        List<OffBoard> offBoard = new ArrayList<>();
        catalogue.relations().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, r) -> s.valueObject(r, "relation")))
                .forEach((Relation relation) -> {
                    String from = idOf(relation.from());
                    String to = idOf(relation.to());
                    boolean fromOn = board.containsKey(from);
                    boolean toOn = board.containsKey(to);
                    if (fromOn && toOn) {
                        lines.add(catalogueLine(relation, board.get(from) == board.get(to), described));
                        return;
                    }
                    if (!fromOn && !toOn) return;
                    EntityRef other = fromOn ? relation.to() : relation.from();
                    if (seenIds.contains(idOf(other))) return;
                    // only an organism the catalogue describes is one to watch for: not a garden program, a compound,
                    // or an entry no domain describes; its line to the board node goes with it
                    Optional<NetworkSide> side = suggestedSide(described.get(other));
                    if (side.isEmpty()) return;
                    String onBoard = fromOn ? from : to;
                    boolean why = relation.why() != null;
                    neighboursOf.get(onBoard).merge(other, why, Boolean::logicalOr);
                    withWhy.merge(other, why, Boolean::logicalOr);
                    suggestedSides.put(other, side.get());
                    offBoard.add(new OffBoard(relation, other, board.get(onBoard) == side.get()));
                });

        Set<EntityRef> chosen = chosen(neighboursOf, withWhy, described);
        for (OffBoard line : offBoard) {
            if (chosen.contains(line.other())) {
                lines.add(catalogueLine(line.relation(), line.arc(), described));
            }
        }
        Comparator<EntityRef> suggestionOrder = suggestionOrder(withWhy, described);
        List<Node> notSeenHereYet = chosen.stream().sorted(suggestionOrder)
                .map(ref -> nodeOf(ref, 0, suggestedSides.get(ref), true, described, linker)).toList();
        List<Node> alsoSuggested = withWhy.keySet().stream().filter(ref -> !chosen.contains(ref))
                .sorted(suggestionOrder)
                .map(ref -> nodeOf(ref, 0, suggestedSides.get(ref), false, described, linker)).toList();

        return new ZoneNetwork(placedPlants, placedVisitors, List.copyOf(lines), notSeenHereYet, alsoSuggested,
                List.copyOf(alsoRecorded), hidden(placedPlants), hidden(placedVisitors));
    }

    /** Whether the board draws anything: at least one plant or visitor on it. Nothing else is drawn without one. */
    public boolean drawable() {
        return concat(plants, visitors).stream().anyMatch(Node::onBoard);
    }

    /** The column of a catalogue neighbour offered to watch for; empty when it is not a described plant or visitor. */
    private static Optional<NetworkSide> suggestedSide(@Nullable NodeSummary summary) {
        return summary == null ? Optional.empty() : NetworkSides.organismSideOf(summary.kind());
    }

    /** One side sorted, its first {@value #BOARD_LIMIT} (or all of them) on the board. */
    private static List<Node> placed(List<Node> side, boolean showAll) {
        side.sort(NODE_ORDER);
        List<Node> placed = new ArrayList<>();
        for (int n = 0; n < side.size(); n++) {
            placed.add(side.get(n).placed(showAll || n < BOARD_LIMIT));
        }
        return List.copyOf(placed);
    }

    private static Integer hidden(List<Node> side) {
        return (int) side.stream().filter(node -> !node.onBoard()).count();
    }

    private static List<Node> concat(List<Node> first, List<Node> second) {
        List<Node> both = new ArrayList<>(first);
        both.addAll(second);
        return both;
    }

    /**
     * The neighbours not seen here yet that make the caps: each board node offers its first {@value #PER_NODE}, those
     * with a why first; then every node's first pick comes before any node's second, a why before none, up to
     * {@value #TOTAL} distinct neighbours.
     */
    private static Set<EntityRef> chosen(Map<String, Map<EntityRef, Boolean>> neighboursOf,
                                         Map<EntityRef, Boolean> withWhy, Map<EntityRef, NodeSummary> described) {
        record Pick(EntityRef ref, boolean why, int rank, int node) {
        }
        List<Pick> picks = new ArrayList<>();
        int node = 0;
        for (Map<EntityRef, Boolean> neighbours : neighboursOf.values()) {
            List<EntityRef> ordered = neighbours.keySet().stream()
                    .sorted(suggestionOrder(neighbours, described)).limit(PER_NODE).toList();
            for (int rank = 0; rank < ordered.size(); rank++) {
                picks.add(new Pick(ordered.get(rank), neighbours.get(ordered.get(rank)), rank, node));
            }
            node++;
        }
        picks.sort(Comparator.comparing(Pick::why, Comparator.reverseOrder())
                .thenComparingInt(Pick::rank)
                .thenComparingInt(Pick::node));
        Set<EntityRef> chosen = new LinkedHashSet<>();
        for (Pick pick : picks) {
            if (chosen.size() == TOTAL) break;
            chosen.add(pick.ref());
        }
        return chosen;
    }

    /** Those with a why first, then by label, then by id. */
    private static Comparator<EntityRef> suggestionOrder(Map<EntityRef, Boolean> withWhy,
                                                         Map<EntityRef, NodeSummary> described) {
        return Comparator.comparing((EntityRef ref) -> Boolean.TRUE.equals(withWhy.get(ref)), Comparator.reverseOrder())
                .thenComparing(ref -> labelOf(ref, described), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ZoneNetwork::idOf);
    }

    private static Line catalogueLine(Relation relation, boolean arc, Map<EntityRef, NodeSummary> described) {
        EntityRef owner = relation.inheritedFrom();
        return new Line(idOf(relation.from()), idOf(relation.to()), owner == null ? Source.CATALOGUE : Source.INHERITED,
                0, Map.of(), relation.why(), owner == null ? null : labelOf(owner, described), arc, true,
                relation.label());
    }

    /** Each kind's phrase with its sightings, most first, then in the kinds' own order. */
    private static Map<String, Integer> kindsOf(Map<InteractionKind, Integer> kinds) {
        Map<String, Integer> phrased = new LinkedHashMap<>();
        kinds.entrySet().stream()
                .sorted(Map.Entry.<InteractionKind, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> phrased.put(entry.getKey().label(), entry.getValue()));
        return Collections.unmodifiableMap(phrased);
    }

    private static Node nodeOf(EntityRef ref, Integer sightings, NetworkSide side, boolean onBoard,
                               Map<EntityRef, NodeSummary> described, EntityRefLinker linker) {
        NodeSummary summary = described.get(ref);
        if (summary == null) {
            return new Node(idOf(ref), readable(ref.displayLabel()), null, sightings, false, null, side, onBoard,
                    false);
        }
        return new Node(idOf(ref), summary.label(), summary.scientificName(), sightings, true, linker.linkFor(ref),
                side, onBoard, Boolean.TRUE.equals(summary.focusable()));
    }

    private static String labelOf(EntityRef ref, Map<EntityRef, NodeSummary> described) {
        NodeSummary summary = described.get(ref);
        return summary == null ? readable(ref.displayLabel()) : summary.label();
    }

    /**
     * {@code domain/slug}, as the home graph's node ids and {@code ?focus=} spell it: the one id the board, the text
     * list and the why panel match references by.
     */
    static String idOf(EntityRef ref) {
        observer.arguments("idOf", i -> i.valueObject(ref, "ref")).throwWhenInvalid();
        return ref.domain().value() + "/" + NamedValues.value(ref.name());
    }

    /** A slug read as words, as the home graph labels an entry no domain describes. */
    private static String readable(String slug) {
        String words = slug.replace('-', ' ');
        return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }
}
