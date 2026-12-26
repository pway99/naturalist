package com.naturalist.catalog;

import com.naturalist.infrastructure.RestApi;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.restapi.Problems;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * The relationship graph for the naturalist app: {@code GET /api/v1/graph?focus=<domain>/<slug>}, the
 * {@link RelationshipView} the console's home page draws too, from the same {@link GraphQuery} (ADR-030 D4), with
 * each entry linked to the app's page for it where the app has one ({@link AppGraphQuery}).
 */
@RestController
@RestApi
class GraphRestController {

    private static final Observer observer = Observer.forClass(GraphRestController.class);

    private static final String NOT_FOUND = "No entry the graph can centre on has that name.";

    private final AppGraphQuery graphQuery;

    GraphRestController(AppGraphQuery graphQuery) {
        this.graphQuery = graphQuery;
    }

    /**
     * The view around {@code focus}, or around the featured entry when no focus is given: which entry the app opens
     * on is the server's call. A focus that is malformed or names nothing focusable is a {@code 404}.
     */
    @GetMapping(value = "/api/v1/graph", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<RelationshipView> graph(@RequestParam(value = "focus", required = false) @Nullable String focus) {
        MethodObserver methodObserver = observer.forMethod("graph");
        // a caller's bad or stale link: an expected refusal of outside input, not a defect of ours. No focus is fine
        if (methodObserver.arguments(i -> i
                .whenNotNull(focus, c -> c
                        .maxLength(focus, GraphFocus.MAX_LENGTH, "focus")
                        .isTrue(focus, GraphFocus::wellFormed, "focusShape")))
                .observe(Level.INFO)
                .isNotValid()) {
            return Problems.answer(HttpStatus.NOT_FOUND, NOT_FOUND);
        }
        if (focus == null) {
            Optional<RelationshipView> featured = graphQuery.featured();
            // our own catalog lost its starting entry
            if (methodObserver.state(s -> s.isPresent(featured, "featuredResolvable")).observe(Level.WARN).isNotValid()) {
                return Problems.answer(HttpStatus.NOT_FOUND, NOT_FOUND);
            }
            return ResponseEntity.ok(featured.get());
        }
        // a focus that names nothing is counted by the query
        return graphQuery.around(focus)
                .map(ResponseEntity::ok)
                .orElseGet(() -> Problems.answer(HttpStatus.NOT_FOUND, NOT_FOUND));
    }
}
