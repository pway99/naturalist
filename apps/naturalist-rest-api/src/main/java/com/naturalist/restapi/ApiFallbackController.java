package com.naturalist.restapi;

import com.naturalist.infrastructure.RestApi;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * An API path no route answers is a {@code 404} in the problem shape, never Boot's error JSON or the console's error
 * page. Every specific mapping is more specific than {@code /api/**}, so this answers only what nothing else does.
 */
@RestController
@RestApi
@Hidden
class ApiFallbackController {

    private static final Observer observer = Observer.forClass(ApiFallbackController.class);

    @RequestMapping("/api/**")
    ResponseEntity<ProblemDetail> unknown() {
        // a stale or mistyped client path: expected traffic
        observer.refused("unknown", "routeKnown").observe(Level.INFO);
        return Problems.answer(HttpStatus.NOT_FOUND, "No API route answers this path.");
    }
}
