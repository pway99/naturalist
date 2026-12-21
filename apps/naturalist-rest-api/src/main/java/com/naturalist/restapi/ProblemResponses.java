package com.naturalist.restapi;

import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Objects;

/**
 * Writes a problem for an answer given outside Spring MVC: the security chain's {@code 401} and {@code 403} under
 * {@code /api/}, which the app's security configuration hands here so that an API call is never answered with a
 * redirect to the login page or an HTML error page.
 */
@Component
public class ProblemResponses {

    private static final Observer observer = Observer.forClass(ProblemResponses.class);

    private final JsonMapper json;

    ProblemResponses(JsonMapper json) {
        this.json = Objects.requireNonNull(json, "json");
    }

    /** Answers {@code response} with the problem for {@code status} and {@code detail}. */
    public void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        observer.arguments("write", i -> i
                .notNull(response, "response")
                .notNull(status, "status")
                .notBlank(detail, "detail"))
                .throwWhenInvalid();
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getOutputStream(), Problems.of(status, detail));
    }
}
