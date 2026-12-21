package com.naturalist.insects;

import com.naturalist.infrastructure.RestApi;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

/**
 * The species card for the naturalist app: {@code GET /api/v1/insects/species/{slug}}, the
 * {@link InsectSpeciesView} {@link InsectViewQuery#speciesView} builds for whoever is signed in (ADR-030 D4).
 */
@RestController
@RestApi
class InsectSpeciesRestController {

    private static final Observer observer = Observer.forClass(InsectSpeciesRestController.class);

    /**
     * The request attribute the app's interceptor sets to the signed-in naturalist's slug, on every request. Read by
     * convention, as {@code insects-console} reads it, so no rest-api module depends on the app's security types.
     */
    static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    private static final String NOT_FOUND = "No insect species has that name.";

    private final InsectViewQuery viewQuery;

    InsectSpeciesRestController(InsectViewQuery viewQuery) {
        this.viewQuery = Objects.requireNonNull(viewQuery, "viewQuery");
    }

    /**
     * The card for {@code slug} as the viewer sees it. A slug that is malformed or names no species is a {@code 404};
     * the answer depends on who is signed in, so no cache keeps it.
     */
    @GetMapping(value = "/api/v1/insects/species/{slug}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<InsectSpeciesView> species(@PathVariable("slug") InsectSpeciesName name, HttpServletRequest request) {
        // a caller's bad or stale link: an expected refusal of outside input, not a defect of ours
        if (observer.arguments("species", i -> i
                .entityName(name, "slug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound();
        }
        // a slug that names no species is an expected miss, answered without a count of its own
        return viewQuery.speciesView(name, viewer(request))
                .map(view -> ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(view))
                .orElseGet(InsectSpeciesRestController::notFound);
    }

    private static @Nullable NaturalistName viewer(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank() ? NaturalistName.of(s) : null;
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
