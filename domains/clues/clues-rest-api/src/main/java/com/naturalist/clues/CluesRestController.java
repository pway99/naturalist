package com.naturalist.clues;

import com.naturalist.catalog.AppLinks;
import com.naturalist.catalog.AppRefLinker;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphFocus;
import com.naturalist.infrastructure.RestApi;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The clues of an entry for the naturalist app: {@code GET /api/v1/clues?focus=<domain>/<slug>}, what
 * {@link ClueQuery#around} answers, with each answer linked as the app's graph links it (ADR-030 D4).
 */
@RestController
@RestApi
class CluesRestController {

    private static final Observer observer = Observer.forClass(CluesRestController.class);

    private static final String NOT_FOUND = "No entry with clues has that name.";

    private final ClueQuery clueQuery;
    private final AppLinks links;

    CluesRestController(ClueQuery clueQuery, EntityRefLinker consoleLinker, List<AppRefLinker> appLinkers) {
        this.clueQuery = clueQuery;
        this.links = new AppLinks(consoleLinker, appLinkers);
    }

    /**
     * The clues of {@code focus}: none when it names nothing that has any, and not complete when they could not be read.
     * A focus that is missing, malformed or too long is a {@code 404}, as the graph answers it. The answer is the same
     * for every visitor, and is checked again on every visit, so a failed lookup is not kept.
     */
    @GetMapping(value = "/api/v1/clues", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<CluesView> clues(@RequestParam(value = "focus", required = false) @Nullable String focus) {
        // a caller's bad or stale link: an expected refusal of outside input, not a defect of ours
        if (observer.arguments("clues", i -> i
                .notNull(focus, "focus")
                .maxLength(focus, GraphFocus.MAX_LENGTH, "focus")
                .isTrue(focus, GraphFocus::wellFormed, "focusShape"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache())
                .body(CluesView.of(clueQuery.around(focus), links));
    }

    /**
     * The API's problem shape (RFC 9457), as {@code com.naturalist.restapi.Problems} writes it; built here because no
     * domain rest-api depends on {@code naturalist-rest-api}.
     */
    private static <T> ResponseEntity<T> notFound() {
        return ResponseEntity.of(ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, NOT_FOUND))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .build();
    }
}
