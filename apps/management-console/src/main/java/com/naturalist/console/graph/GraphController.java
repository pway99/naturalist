package com.naturalist.console.graph;

import com.naturalist.catalog.GraphFocus;
import com.naturalist.catalog.GraphQuery;
import com.naturalist.catalog.RelationshipView;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;
import java.util.Optional;

/**
 * The public relationship graph: the one-hop neighbourhood of an insect, plant or compound as JSON, scoped to one of
 * the viewer's zones by {@code ?zone=} ({@link ZoneScopedGraphQuery}).
 */
@RestController
public class GraphController {

    private static final Observer observer = Observer.forClass(GraphController.class);

    private final GraphQuery graphQuery;
    private final ZoneScopedGraphQuery zoneScope;

    GraphController(GraphQuery graphQuery, ZoneScopedGraphQuery zoneScope) {
        this.graphQuery = Objects.requireNonNull(graphQuery, "graphQuery");
        this.zoneScope = Objects.requireNonNull(zoneScope, "zoneScope");
    }

    /**
     * {@code focus} is {@code <domain>/<slug>}; anything that does not resolve to a focusable entry is a 404. A
     * {@code zone} that does not apply to the viewer is ignored, and the answer is the public graph.
     */
    @GetMapping("/graph")
    ResponseEntity<GraphView> graph(@RequestParam(value = "focus", required = false) String focus,
                                    @RequestParam(value = "zone", required = false) @Nullable ZoneId zone,
                                    HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("graph");
        // a zone in the URL that does not bind, or is not a valid id, is the caller's bad link: counted where it
        // arrives, and the public graph is the answer
        boolean zoneReadable = !methodObserver.arguments(i -> i
                .isTrue(request.getParameter("zone") == null || zone != null, "zoneReadable")
                .whenNotNull(zone, z -> z.entityId(zone, "zone")))
                .observe(Level.INFO)
                .isNotValid();
        @Nullable ZoneId scope = zoneReadable ? zone : null;
        // a caller's bad or stale link: an expected refusal of outside input, not a defect of ours
        if (methodObserver.arguments(i -> i
                .notNull(focus, "focus")
                .maxLength(focus, GraphFocus.MAX_LENGTH, "focus")
                .isTrue(focus, GraphFocus::wellFormed, "focusShape"))
                .observe(Level.INFO)
                .isNotValid()) {
            return ResponseEntity.notFound().build();
        }
        // an entry that names nothing focusable is counted by the query
        Optional<RelationshipView> view = graphQuery.around(focus);
        if (view.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(zoneScope.scoped(GraphView.of(view.get()), scope, request));
    }
}
