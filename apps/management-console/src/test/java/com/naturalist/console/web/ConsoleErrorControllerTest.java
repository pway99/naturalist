package com.naturalist.console.web;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import notnaturalist.ThrowingInvocationHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The edge backstop (B3): every exception the container dispatches to {@code /error} is counted under
 * {@code unhandled.} and the first {@code com.naturalist} frame's {@code Class.method}, and the caller
 * gets a 500 with the self-contained page (or an empty body when it did not ask for HTML). Spring's own
 * 4xx answers are counted at INFO by status. Only a real port runs the container's error dispatch, so
 * the failures here come from a handler and a filter of this test's own.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConsoleErrorControllerTest {

    private static final String FAILURE_DETAIL = "detail-a-visitor-must-not-see";
    private static final String FAILING_PATH = "/insects/test-only-backstop";
    private static final String FILTER_TRIGGER = "X-Test-Backstop-Filter";
    private static final String MAPPER_PATH = "/insects/test-only-mapper";

    @TestConfiguration
    static class Failures {
        @Bean
        FailingController failingController() {
            return new FailingController();
        }

        @Bean
        FilterRegistrationBean<Filter> failingFilter() {
            FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(new FailingFilter());
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
            return registration;
        }
    }

    /** A mapper interface: package-private, so its JDK proxy class is generated in this package. */
    interface SubjectsMapper {
        String selectByNaturalistAndSubjects();
    }

    @RestController
    static class FailingController {
        @GetMapping(FAILING_PATH)
        String fail() {
            throw new IllegalStateException(FAILURE_DETAIL);
        }

        /** Fails as a MyBatis mapper call does: inside a handler outside the code base, behind a JDK proxy. */
        @GetMapping(MAPPER_PATH)
        String failInMapper() {
            SubjectsMapper mapper = (SubjectsMapper) Proxy.newProxyInstance(SubjectsMapper.class.getClassLoader(),
                    new Class<?>[]{SubjectsMapper.class}, new ThrowingInvocationHandler(FAILURE_DETAIL));
            return mapper.selectByNaturalistAndSubjects();
        }
    }

    static class FailingFilter implements Filter {
        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
                throws IOException, ServletException {
            if (((HttpServletRequest) request).getHeader(FILTER_TRIGGER) != null) {
                throw new IllegalArgumentException(FAILURE_DETAIL);
            }
            chain.doFilter(request, response);
        }
    }

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @BeforeEach
    void bind() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbind() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void theAppHasOneErrorController_andItIsTheBackstop() {
        Map<String, ErrorController> controllers = context.getBeansOfType(ErrorController.class);

        assertThat(controllers.values()).singleElement().isInstanceOf(ConsoleErrorController.class);
    }

    @Test
    void aHandlerThatThrows_isCountedWhereItThrew_andAnswersTheFriendlyPage() throws Exception {
        HttpResponse<String> response = send(FAILING_PATH, "text/html", false);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("text/html"));
        assertThat(response.body()).contains("Something went wrong").doesNotContain(FAILURE_DETAIL);
        assertThat(unhandled("ConsoleErrorControllerTest$FailingController.fail", "IllegalStateException"))
                .isEqualTo(1);
    }

    /**
     * Found in the running app, not by a test: a SQL failure in a MyBatis mapper was counted under
     * {@code unhandled.$Proxy128.selectByNaturalistAndSubjects}, the JDK proxy's generated class, whose
     * number says nothing and changes between runs. The count names the mapper interface instead.
     */
    @Test
    void aFailureBehindAJdkProxy_isCountedUnderTheProxiedInterface() throws Exception {
        HttpResponse<String> response = send(MAPPER_PATH, "text/html", false);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(unhandled("ConsoleErrorControllerTest$SubjectsMapper.selectByNaturalistAndSubjects",
                "IllegalStateException")).isEqualTo(1);
        double proxyNamed = meters.find("naturalist.invariant.check").tag("kind", "caught").counters().stream()
                .filter(c -> c.getId().getTag("name").contains("$Proxy"))
                .mapToDouble(Counter::count).sum();
        assertThat(proxyNamed).isZero();
    }

    @Test
    void aRequestThatDidNotAskForHtml_getsAnEmptyBody() throws Exception {
        HttpResponse<String> response = send(FAILING_PATH, "application/json", false);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEmpty();
        assertThat(unhandled("ConsoleErrorControllerTest$FailingController.fail", "IllegalStateException"))
                .isEqualTo(1);
    }

    @Test
    void aFilterThatThrows_isCountedWhereItThrew() throws Exception {
        HttpResponse<String> response = send("/", "text/html", true);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain(FAILURE_DETAIL);
        assertThat(unhandled("ConsoleErrorControllerTest$FailingFilter.doFilter", "IllegalArgumentException"))
                .isEqualTo(1);
    }

    @Test
    void springsOwn404_isCountedAtInfoByStatus_andNotAsUnhandled() throws Exception {
        HttpResponse<String> response = send("/css/test-only-missing.css", "text/html", false);

        assertThat(response.statusCode()).isEqualTo(404);
        Counter status = meters.find("naturalist.invariant.check")
                .tag("name", "ConsoleErrorController.error.status404")
                .tag("level", "info")
                .counter();
        assertThat(status).isNotNull();
        assertThat(status.count()).isEqualTo(1);
        // Counters other tests registered on the global composite replay here at zero, so sum them.
        double unhandled = meters.find("naturalist.invariant.check").tag("kind", "caught")
                .tag("class", "ConsoleErrorController").counters().stream()
                .mapToDouble(Counter::count).sum();
        assertThat(unhandled).isZero();
    }

    @Test
    void aDirectRequestForTheErrorPath_isA404() throws Exception {
        HttpResponse<String> response = send("/error", "text/html", false);

        assertThat(response.statusCode()).isEqualTo(404);
        Counter status = meters.find("naturalist.invariant.check")
                .tag("name", "ConsoleErrorController.error.status404")
                .counter();
        assertThat(status).isNotNull();
        assertThat(status.count()).isEqualTo(1);
    }

    private HttpResponse<String> send(String path, String accept, boolean failInFilter) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Accept", accept)
                .GET();
        if (failInFilter) {
            request.header(FILTER_TRIGGER, "on");
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private double unhandled(String where, String exception) {
        Counter counter = meters.find("naturalist.invariant.check")
                .tag("name", "ConsoleErrorController.error.unhandled." + where)
                .tag("exception", exception)
                .tag("handling", "swallowed")
                .tag("kind", "caught")
                .counter();
        return counter == null ? 0 : counter.count();
    }
}
