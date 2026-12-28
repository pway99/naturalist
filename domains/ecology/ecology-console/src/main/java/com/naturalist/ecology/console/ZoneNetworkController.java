package com.naturalist.ecology.console;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphNode;
import com.naturalist.catalog.GraphNodeCollection;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.catalog.Surroundings;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.Interaction;
import com.naturalist.ecology.journal.InteractionKind;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.PairSeen;
import com.naturalist.ecology.journal.ParticipantSeen;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.ZoneSightings;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneQuery;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A zone's plant–visitor network, from the viewer's own sightings there: the page at
 * {@code /journal/zones/{zone}/network} and the why panel of one pair at {@code .../network/pair}.
 *
 * <p>The zone must be one the viewer can see ({@link ZoneInfo#visibleTo}); every other zone, and a zone that does not
 * exist, is the same {@code 404}. Sightings are always read for the viewer only. The page draws with
 * {@code zone-network.js} and lists the same pairs as text, so it reads without JavaScript; the why panel answers a
 * fragment to htmx and a whole page otherwise.
 */
@Controller
@RequestMapping("/journal/zones")
public class ZoneNetworkController {

    private static final Observer observer = Observer.forClass(ZoneNetworkController.class);

    /** Written by the app's NaturalistHeaderInterceptor (same literal, by convention). */
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";
    private static final String LOGIN = "redirect:/login";

    /** A node id as the page and the home graph spell it: {@code domain/slug}. */
    private static final Pattern NODE_ID = Pattern.compile("[a-z0-9-]+/[a-z0-9-]+");
    /** The longest node id a pair link carries. */
    static final int MAX_NODE_ID_LENGTH = 200;
    /** The furthest page of a pair's sightings asked for; beyond it the request is not one the page made. */
    static final int MAX_PAIR_PAGE = 10_000;
    /** A seen line's width in px is {@code min(2 + 2 × (sightings − 1), 8)}; a catalogue line is the narrowest. */
    static final int MIN_WIDTH = 2;
    static final int MAX_WIDTH = 8;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final JournalQuery journalQuery;
    private final ZoneQuery zoneQuery;
    private final RelationshipGraph graph;
    private final EntityRefLinker linker;

    ZoneNetworkController(JournalQuery journalQuery, ZoneQuery zoneQuery, RelationshipGraph graph,
                          EntityRefLinker linker) {
        this.journalQuery = journalQuery;
        this.zoneQuery = zoneQuery;
        this.graph = graph;
        this.linker = linker;
    }

    @GetMapping("/{zone}/network")
    String network(@PathVariable(required = false) ZoneId zone,
                   @RequestParam(name = "all", required = false) @Nullable Boolean all, HttpServletRequest request,
                   HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("network");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        Optional<ZoneInfo> found = visibleZone(methodObserver, me.get(), zone);
        if (found.isEmpty()) {
            return notFound(response);
        }
        boolean showAll = Boolean.TRUE.equals(all);
        ZoneSightings seen = seen(methodObserver, me.get(), zone);
        Set<EntityRef> refs = participantRefs(methodObserver, seen);
        Map<EntityRef, NodeSummary> summaries = graph.describe(refs);
        Surroundings catalogue = graph.touching(refs);
        ZoneNetwork network = ZoneNetwork.of(seen, catalogue, summaries, linker, showAll);

        String zoneText = NamedValues.value(zone).toString();
        String networkHref = "/journal/zones/" + zoneText + "/network";
        Map<String, ZoneNetwork.Node> nodes = nodesById(network);
        List<ZoneNetworkViews.PairLine> pairs = network.lines().stream()
                .map(line -> pairLine(line, nodes, networkHref))
                .toList();
        int total = network.plants().size() + network.visitors().size();
        boolean truncated = network.hiddenPlants() + network.hiddenVisitors() > 0;
        model.addAttribute("network", new ZoneNetworkViews.NetworkPage(zoneText,
                NamedValues.value(found.get().name()), "/zones/" + zoneText,
                network.drawable() ? drawing(methodObserver, zoneText, network, networkHref) : "", pairs,
                network.plants(),
                network.visitors(), network.notSeenHereYet(), network.alsoSuggested(), network.alsoRecorded(), total,
                truncated ? networkHref + "?all=true" : "", "/journal/sightings/new?zone=" + zoneText));
        return "ecology/zoneNetwork";
    }

    @GetMapping("/{zone}/network/pair")
    String pair(@PathVariable(required = false) ZoneId zone,
                @RequestParam(name = "first", required = false) @Nullable String first,
                @RequestParam(name = "second", required = false) @Nullable String second,
                @RequestParam(name = "page", required = false, defaultValue = "0") Integer page,
                @RequestHeader(name = "HX-Request", required = false) @Nullable String htmx,
                HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("pair");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        // a pair link the page never made (a malformed id, a page out of range) is expected traffic, answered 404
        if (methodObserver.arguments(i -> i
                .notNull(first, "first")
                .whenNotNull(first, f -> f
                        .maxLength(first, MAX_NODE_ID_LENGTH, "first")
                        .isTrue(NODE_ID.matcher(first).matches(), "firstShape"))
                .notNull(second, "second")
                .whenNotNull(second, s -> s
                        .maxLength(second, MAX_NODE_ID_LENGTH, "second")
                        .isTrue(NODE_ID.matcher(second).matches(), "secondShape"))
                .inRange(page, 0, MAX_PAIR_PAGE, "page"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response);
        }
        Optional<ZoneInfo> found = visibleZone(methodObserver, me.get(), zone);
        if (found.isEmpty()) {
            return notFound(response);
        }
        ZoneSightings seen = seen(methodObserver, me.get(), zone);
        Set<EntityRef> refs = participantRefs(methodObserver, seen);
        Surroundings catalogue = graph.touching(refs);
        // the catalogue is our own read: one that is missing its parts is counted and read as saying nothing
        boolean catalogueUsable = !methodObserver.state(i -> i
                .notNull(catalogue, "catalogue")
                .isTrue(catalogue, Surroundings::hasItsParts, "hasItsParts"))
                .observe(Level.WARN)
                .isNotValid();
        List<Relation> relations = catalogueUsable ? catalogue.relations().stream()
                .filter(methodObserver.validState(Level.WARN, (s, relation) -> s.valueObject(relation, "relation")))
                .toList() : List.of();
        GraphNodeCollection catalogueNodes = catalogueUsable ? catalogue.nodes() : GraphNodeCollection.empty();
        // the pair's ends are what the page draws: a participant seen here, or the catalogue's neighbour of one
        Map<String, EntityRef> known = new HashMap<>();
        refs.forEach(ref -> known.put(idOf(ref), ref));
        relations.forEach(relation -> {
            known.putIfAbsent(idOf(relation.from()), relation.from());
            known.putIfAbsent(idOf(relation.to()), relation.to());
        });
        EntityRef a = known.get(first);
        EntityRef b = known.get(second);
        if (methodObserver.state(i -> i
                .isTrue(a != null, "firstOnNetwork")
                .isTrue(b != null, "secondOnNetwork")
                .isTrue(a == null || !a.equals(b), "pairDistinct"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response);
        }

        Map<EntityRef, NodeSummary> summaries = new HashMap<>();
        catalogueNodes.stream()
                .filter(methodObserver.validState(Level.WARN, (s, node) -> s.valueObject(node, "node")))
                .filter(node -> node.summary() != null)
                .forEach((GraphNode node) -> summaries.put(node.ref(), node.summary()));
        summaries.putAll(graph.describe(Set.of(a, b)));

        String zoneText = NamedValues.value(zone).toString();
        String networkHref = "/journal/zones/" + zoneText + "/network";
        Optional<PairSeen> pairSeen = seen.pairs().stream()
                .filter(methodObserver.validState(Level.WARN, (s, p) -> s.valueObject(p, "pair")))
                .filter(p -> samePair(p.first(), p.second(), a, b))
                .findFirst();
        List<ZoneNetworkViews.KindCount> kinds = pairSeen.map(p -> kindCounts(p.kinds())).orElse(List.of());

        PageRequest pageRequest = PageRequest.console(page);
        Page<Sighting> sightingRows = journalQuery.sightings().inZoneForPair(me.get(), zone, a, b, pageRequest);
        Page<Sighting> sightings = methodObserver.state(s -> s.valueObject(sightingRows, "sightingPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(sightingRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "sighting"))))
                .otherwise(() -> Pages.empty(pageRequest));
        String pairHref = pairHref(networkHref, idOf(a), idOf(b));
        List<JournalViews.Link> links = sightings.content().stream()
                .map(sighting -> new JournalViews.Link(sightingLabel(sighting, a, b),
                        "/journal/sightings/" + NamedValues.value(sighting.id())))
                .toList();
        List<ZoneNetworkViews.CatalogueLine> catalogueLines = relations.stream()
                .filter(relation -> samePair(relation.from(), relation.to(), a, b))
                .map(relation -> new ZoneNetworkViews.CatalogueLine(labelOf(relation.from(), summaries),
                        relation.label(), labelOf(relation.to(), summaries),
                        relation.why() == null ? "" : relation.why().elementary(),
                        relation.inheritedFrom() == null ? "" : labelOf(relation.inheritedFrom(), summaries)))
                .toList();

        model.addAttribute("pair", new ZoneNetworkViews.PairPage(NamedValues.value(found.get().name()), networkHref,
                labelOf(a, summaries), labelOf(b, summaries), kinds, links,
                page > 0 ? pairHref + "&page=" + (page - 1) : "",
                sightings.hasNext() ? pairHref + "&page=" + (page + 1) : "", catalogueLines));
        // htmx sends "true" or no header at all: anything else is counted, and answered with the whole page
        boolean fragment = methodObserver.arguments(i -> i
                .isTrue(htmx == null || "true".equals(htmx), "htmx"))
                .observe(Level.INFO)
                .whenValid(() -> htmx != null)
                .otherwise(() -> false);
        model.addAttribute("fragment", fragment);
        return "ecology/zoneNetworkPair";
    }

    // ---- reads ----------------------------------------------------------------------------------------------

    /**
     * The zone, when it is one the viewer can see; otherwise empty, counted at INFO and answered as not found. A zone
     * that is not well formed is counted at WARN and treated the same; a lookup that fails is counted and swallowed.
     */
    private Optional<ZoneInfo> visibleZone(MethodObserver methodObserver, NaturalistName viewer,
                                           @Nullable ZoneId zone) {
        if (methodObserver.arguments(i -> i.entityId(zone, "zone")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        Optional<ZoneInfo> found;
        try {
            found = zoneQuery.info().getByName(zone);
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("zoneLookup", unavailable, Handling.SWALLOWED);
            return Optional.empty();
        }
        Optional<ZoneInfo> usable = found
                .filter(methodObserver.validState(Level.WARN, (s, info) -> s.namedEntity(info, "zoneInfo")));
        boolean visible = usable.filter(info -> info.visibleTo(viewer)).isPresent();
        if (methodObserver.state(i -> i
                .isTrue(visible, "zoneVisible"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        return usable;
    }

    /** The viewer's summary of the zone; one whose lists are missing is counted at WARN and read as nothing seen. */
    private ZoneSightings seen(MethodObserver methodObserver, NaturalistName viewer, ZoneId zone) {
        ZoneSightings seen = journalQuery.sightings().inZone(viewer, zone);
        if (methodObserver.state(i -> i
                .notNull(seen, "zoneSightings")
                .whenNotNull(seen, s -> s
                        .notNull(seen.participants(), "participants")
                        .notNull(seen.pairs(), "pairs")))
                .observe(Level.WARN)
                .isNotValid()) {
            return new ZoneSightings(zone, List.of(), List.of());
        }
        return seen;
    }

    /** Every participant's reference, for the one describe and the one catalogue read; a broken one is left out. */
    private static Set<EntityRef> participantRefs(MethodObserver methodObserver, ZoneSightings seen) {
        return seen.participants().stream()
                .filter(methodObserver.validState(Level.WARN, (s, p) -> s.valueObject(p, "participant")))
                .map(ParticipantSeen::ref)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    // ---- the page ---------------------------------------------------------------------------------------------

    private static Map<String, ZoneNetwork.Node> nodesById(ZoneNetwork network) {
        Map<String, ZoneNetwork.Node> nodes = new HashMap<>();
        Stream.of(network.plants(), network.visitors(), network.notSeenHereYet(), network.alsoSuggested(),
                network.alsoRecorded())
                .flatMap(List::stream)
                .forEach(node -> nodes.putIfAbsent(node.id(), node));
        return nodes;
    }

    private static ZoneNetworkViews.PairLine pairLine(ZoneNetwork.Line line, Map<String, ZoneNetwork.Node> nodes,
                                                      String networkHref) {
        String first = labelOf(line.from(), nodes);
        String second = labelOf(line.to(), nodes);
        String href = pairHref(networkHref, line.from(), line.to());
        if (line.source() == ZoneNetwork.Source.SEEN) {
            String kinds = line.kinds().entrySet().stream()
                    .map(entry -> entry.getKey() + " " + entry.getValue())
                    .collect(Collectors.joining(", "));
            return new ZoneNetworkViews.PairLine(first, second, true,
                    "seen together in " + sightings(line.sightings()), kinds, "", href);
        }
        String label = line.label() == null ? "" : line.label();
        String note = line.inherited() == null ? "" : "inherited from " + line.inherited();
        return new ZoneNetworkViews.PairLine(first, second, false, label, "", note, href);
    }

    /**
     * The drawing's data: the board's nodes in column order (plants, then visitors, then the catalogue's neighbours
     * not seen here yet), and the lines both of whose ends are drawn, each with its width and its why panel's link.
     * A failure to write it is counted and the page shows its text list alone.
     */
    private static String drawing(MethodObserver methodObserver, String zone, ZoneNetwork network,
                                  String networkHref) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        Stream.of(network.plants(), network.visitors())
                .flatMap(List::stream)
                .filter(ZoneNetwork.Node::onBoard)
                .forEach(node -> nodes.add(node(node, true)));
        network.notSeenHereYet().forEach(node -> nodes.add(node(node, false)));
        List<Map<String, Object>> lines = network.lines().stream()
                .filter(ZoneNetwork.Line::drawn)
                .map(line -> {
                    Map<String, Object> drawn = new LinkedHashMap<>();
                    drawn.put("from", line.from());
                    drawn.put("to", line.to());
                    drawn.put("source", line.source().name());
                    drawn.put("label", line.label() == null ? "" : line.label());
                    drawn.put("sightings", line.sightings());
                    drawn.put("width", widthOf(line));
                    drawn.put("arc", line.arc());
                    drawn.put("href", pairHref(networkHref, line.from(), line.to()));
                    return drawn;
                })
                .toList();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("zone", zone);
        data.put("nodes", nodes);
        data.put("lines", lines);
        try {
            return scriptSafe(JSON.writeValueAsString(data));
        } catch (JsonProcessingException e) {
            methodObserver.noticeError("jsonSerializeNetwork", e, Handling.SWALLOWED);
            return "";
        }
    }

    private static Map<String, Object> node(ZoneNetwork.Node node, boolean seenHere) {
        Map<String, Object> drawn = new LinkedHashMap<>();
        drawn.put("id", node.id());
        drawn.put("label", node.label());
        drawn.put("side", node.side().name());
        drawn.put("sightings", node.sightings());
        drawn.put("known", node.known());
        drawn.put("focusable", node.focusable());
        drawn.put("seenHere", seenHere);
        return drawn;
    }

    /** {@code min(2 + 2 × (sightings − 1), 8)} px for a seen line; the narrowest for a catalogue line. */
    private static int widthOf(ZoneNetwork.Line line) {
        if (line.source() != ZoneNetwork.Source.SEEN || line.sightings() < 1) {
            return MIN_WIDTH;
        }
        return Math.min(MIN_WIDTH + 2 * (line.sightings() - 1), MAX_WIDTH);
    }

    /**
     * JSON that can sit inside a {@code <script>} element: {@code <}, {@code >} and {@code &} become JSON unicode
     * escapes, so no text in the data can end the element early. The escapes read back as the same characters.
     */
    private static String scriptSafe(String json) {
        return json.replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");
    }

    // ---- the why panel ---------------------------------------------------------------------------------------

    /** Each kind's phrase with its sightings, most first, then in the kinds' own order. */
    private static List<ZoneNetworkViews.KindCount> kindCounts(Map<InteractionKind, Integer> kinds) {
        return kinds.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                .sorted(Map.Entry.<InteractionKind, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> new ZoneNetworkViews.KindCount(entry.getKey().label(), entry.getValue()))
                .toList();
    }

    /** A sighting by its garden date, with the kinds it recorded between the two ("10 Mar 2026: visiting"). */
    private static String sightingLabel(Sighting sighting, EntityRef a, EntityRef b) {
        String day = DAY.format(sighting.observedOn().atZone(JournalSettings.GARDEN));
        String kinds = sighting.interactions().stream()
                .filter(Objects::nonNull)
                .filter(interaction -> samePair(interaction.subject(), interaction.object(), a, b))
                .map(Interaction::kind)
                .filter(Objects::nonNull)
                .sorted(Comparator.naturalOrder())
                .map(InteractionKind::label)
                .distinct()
                .collect(Collectors.joining(", "));
        return kinds.isEmpty() ? day : day + ": " + kinds;
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    /**
     * Whether {@code x} and {@code y} are {@code a} and {@code b}, in either order, matched by {@link ZoneNetwork#idOf}
     * as the board matches them, so a line the board draws is the line the why panel explains.
     */
    private static boolean samePair(EntityRef x, EntityRef y, EntityRef a, EntityRef b) {
        String xId = idOf(x);
        String yId = idOf(y);
        String aId = idOf(a);
        String bId = idOf(b);
        return (aId.equals(xId) && bId.equals(yId)) || (aId.equals(yId) && bId.equals(xId));
    }

    private static String pairHref(String networkHref, String first, String second) {
        return networkHref + "/pair?first=" + URLEncoder.encode(first, StandardCharsets.UTF_8)
                + "&second=" + URLEncoder.encode(second, StandardCharsets.UTF_8);
    }

    private static String sightings(int count) {
        return count + (count == 1 ? " sighting" : " sightings");
    }

    private static String labelOf(String id, Map<String, ZoneNetwork.Node> nodes) {
        ZoneNetwork.Node node = nodes.get(id);
        return node == null ? readable(id.substring(id.indexOf('/') + 1)) : node.label();
    }

    private static String labelOf(EntityRef ref, Map<EntityRef, NodeSummary> summaries) {
        NodeSummary summary = summaries.get(ref);
        return summary == null ? readable(ref.displayLabel()) : summary.label();
    }

    /** {@code domain/slug}: the network's one node id. */
    private static String idOf(EntityRef ref) {
        return ZoneNetwork.idOf(ref);
    }

    /** A slug read as words, as the network labels an entry no domain describes. */
    private static String readable(String slug) {
        String words = slug.replace('-', ' ');
        return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    private static Optional<NaturalistName> signedIn(MethodObserver methodObserver, HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        Optional<NaturalistName> me = slug instanceof String s && !s.isBlank()
                ? Optional.of(NaturalistName.of(s)) : Optional.empty();
        methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO);
        // the principal's name is our own code's value: one that breaks its rules is a fault, never read with
        me.ifPresent(name -> methodObserver.state(i -> i
                .entityName(name, "viewer"))
                .throwWhenInvalid());
        return me;
    }

    /** The one 404: the same page for a zone that does not exist, one the viewer cannot see, and a pair not on it. */
    private static String notFound(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        return "ecology/not-found";
    }
}
