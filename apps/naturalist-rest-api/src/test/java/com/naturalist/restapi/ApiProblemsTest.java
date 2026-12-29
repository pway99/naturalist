package com.naturalist.restapi;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.RestApi;
import com.naturalist.test.observability.ObserverCounts;
import io.swagger.v3.oas.annotations.Hidden;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What {@link ApiProblems} makes of what an API controller throws: a problem, never Boot's error JSON. */
@SpringBootTest(classes = {ApiTestApplication.class, ApiProblemsTest.Probe.class})
class ApiProblemsTest {

    /** An API route that fails on request, and reads an integer. Hidden from the OpenAPI document. */
    @RestController
    @RestApi
    @Hidden
    static class Probe {

        @GetMapping("/api/v1/probe")
        String probe(@RequestParam("count") int count) {
            if (count < 0) throw new IllegalStateException("secret internals: connection to db-7 refused");
            return "ok";
        }
    }

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void failure_isA500Problem_withNoWordOfIt_andNoticed() throws Exception {
        mockMvc.perform(get("/api/v1/probe").param("count", "-1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(content().string(not(containsString("db-7"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));

        assertThat(counts.violations("ApiProblems.failed.apiHandle")).hasSize(1);
    }

    @Test
    void missingParameter_isA400Problem() throws Exception {
        mockMvc.perform(get("/api/v1/probe"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unreadableParameter_isA400Problem() throws Exception {
        mockMvc.perform(get("/api/v1/probe").param("count", "many"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unansweredMethod_isAProblem() throws Exception {
        mockMvc.perform(post("/api/v1/probe"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void failed_withoutAFailure_stillAnswersThe500() {
        ProblemDetail problem = new ApiProblems().failed(null);

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(counts.violations("ApiProblems.failed.failure")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void answer_withoutAStatusOrADetail_isRefused() {
        assertThatThrownBy(() -> Problems.answer(null, " ")).isInstanceOf(InvariantViolationException.class);

        assertThat(counts.violations("Problems.answer.status")).hasSize(1);
        assertThat(counts.violations("Problems.answer.detail")).hasSize(1);
    }
}
