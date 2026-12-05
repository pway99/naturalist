package com.naturalist.console.web;

import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import jakarta.servlet.DispatcherType;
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
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The edge backstop (B3): every exception the container dispatches to {@code /error} is counted under
 * {@code unhandled.} and the first {@code com.naturalist} frame's {@code Class.method}, and the caller
 * gets a 500 with the self-contained page (or an empty body when it did not ask for HTML). Spring's own
 * 4xx answers are counted at INFO by status. Only a real port runs the container's error dispatch, so
 * the failures here come from a handler and a filter of this test's own.
 *
 * <p>The container counts on its own request threads, not the test's, so a filter of this test's own
 * binds the running test's counts there ({@link ObserverCounts#bind} is per thread), around the request
 * and around the error dispatch. One test's counts are bound at a time, so this class runs its tests one
 * by one.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Execution(ExecutionMode.SAME_THREAD)
class ConsoleErrorControllerTest {

    /** The running test's counts, read by {@link BindingFilter} on the container's threads. */
    private static final AtomicReference<ObserverCounts> SERVER_COUNTS = new AtomicReference<>(ObserverCounts.create());

    private static final String FAILURE_DETAIL = "detail-a-visitor-must-not-see";
    private static final String FAILING_PATH = "/insects/test-only-backstop";
    private static final String FILTER_TRIGGER = "X-Test-Backstop-Filter";
    private static final String MAPPER_PATH = "/insects/test-only-mapper";

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @TestConfiguration
    static class Failures {
        @Bean
        FailingController failingController() {
            return new FailingController();
        }

        @Bean
        FilterRegistrationBean<Filter> failingFilter() {
            FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(new FailingFilter());
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
            return registration;
        }

        @Bean
        FilterRegistrationBean<Filter> bindingFilter() {
            FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(new BindingFilter());
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
            registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
            return registration;
        }
    }

    /** Counts what the request (or its error dispatch) observes in the running test's counts. */
    static class BindingFilter implements Filter {
        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
                throws IOException, ServletException {
            try (ObserverCounts.Binding _ = SERVER_COUNTS.get().bind()) {
                chain.doFilter(request, response);
            }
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

    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @BeforeEach
    void bind() {
        SERVER_COUNTS.set(counts);
    }

    @AfterEach
    void unbind() {
        SERVER_COUNTS.set(ObserverCounts.create());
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
        assertThat(counts.violations("ConsoleErrorController.error.unhandled.ConsoleErrorControllerTest$FailingController.fail"))
                .extracting(ObserverCount::exception, ObserverCount::handling, ObserverCount::kind)
                .containsExactly(tuple("IllegalStateException", "swallowed", "caught"));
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
        assertThat(counts.violations("ConsoleErrorController.error.unhandled.ConsoleErrorControllerTest$SubjectsMapper.selectByNaturalistAndSubjects"))
                .extracting(ObserverCount::exception, ObserverCount::handling, ObserverCount::kind)
                .containsExactly(tuple("IllegalStateException", "swallowed", "caught"));
        assertThat(counts.violations()).filteredOn(r -> "caught".equals(r.kind()) && r.name().contains("$Proxy"))
                .isEmpty();
    }

    @Test
    void aRequestThatDidNotAskForHtml_getsAnEmptyBody() throws Exception {
        HttpResponse<String> response = send(FAILING_PATH, "application/json", false);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEmpty();
        assertThat(counts.violations("ConsoleErrorController.error.unhandled.ConsoleErrorControllerTest$FailingController.fail"))
                .extracting(ObserverCount::exception, ObserverCount::handling, ObserverCount::kind)
                .containsExactly(tuple("IllegalStateException", "swallowed", "caught"));
    }

    @Test
    void aFilterThatThrows_isCountedWhereItThrew() throws Exception {
        HttpResponse<String> response = send("/", "text/html", true);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain(FAILURE_DETAIL);
        assertThat(counts.violations("ConsoleErrorController.error.unhandled.ConsoleErrorControllerTest$FailingFilter.doFilter"))
                .extracting(ObserverCount::exception, ObserverCount::handling, ObserverCount::kind)
                .containsExactly(tuple("IllegalArgumentException", "swallowed", "caught"));
    }

    @Test
    void springsOwn404_isCountedAtInfoByStatus_andNotAsUnhandled() throws Exception {
        HttpResponse<String> response = send("/css/test-only-missing.css", "text/html", false);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(counts.violations("ConsoleErrorController.error.status404"))
                .singleElement().extracting(ObserverCount::level).isEqualTo("info");
        assertThat(counts.all()).filteredOn(r -> "caught".equals(r.kind()) && "ConsoleErrorController".equals(r.className()))
                .isEmpty();
    }

    @Test
    void aDirectRequestForTheErrorPath_isA404() throws Exception {
        HttpResponse<String> response = send("/error", "text/html", false);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(counts.checks("ConsoleErrorController.error.status404")).hasSize(1);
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
}
