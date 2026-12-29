package com.naturalist.restapi;

import com.naturalist.observability.Observer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/**
 * The API's one shape for an answer that is not a success: Spring's {@link ProblemDetail} (RFC 9457), written as
 * {@code application/problem+json}. The detail is fixed text chosen here; it never carries an exception message, a
 * stack trace or what the caller sent.
 */
public final class Problems {

    private static final Observer observer = Observer.forClass(Problems.class);

    private Problems() {
    }

    /** A problem with {@code status}, its reason phrase as the title, and {@code detail}. */
    public static ProblemDetail of(HttpStatus status, String detail) {
        observer.arguments("of", i -> i
                .notNull(status, "status")
                .notBlank(detail, "detail"))
                .throwWhenInvalid();
        return ProblemDetail.forStatusAndDetail(status, detail);
    }

    /**
     * {@link #of} as a response entity, so a handler answers a problem without throwing. The content type is set here,
     * because a route that {@code produces} JSON would otherwise label its problem plain JSON.
     */
    public static <T> ResponseEntity<T> answer(HttpStatus status, String detail) {
        observer.arguments("answer", i -> i
                .notNull(status, "status")
                .notBlank(detail, "detail"))
                .throwWhenInvalid();
        return ResponseEntity.of(of(status, detail))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .build();
    }
}
