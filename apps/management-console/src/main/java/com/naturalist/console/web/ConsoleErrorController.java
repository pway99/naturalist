package com.naturalist.console.web;

import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorAttributes;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.context.request.ServletWebRequest;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The edge backstop (B3): the app's one {@code /error} mapping, which replaces Boot's
 * {@code BasicErrorController}. Every failure the container dispatches here, from a handler, a template
 * that failed while rendering or a filter, reaches it, so it is the one place every request that went
 * wrong passes through.
 *
 * <ul>
 *   <li><b>An exception with a 5xx status</b> (or none): noticed under {@code unhandled.} plus the
 *       {@code Class.method} of the first {@code com.naturalist} frame, {@link Handling#SWALLOWED}. It is
 *       counted whether or not something upstream noticed it too (Pat, 2026-11-29): the two counts
 *       together say which code path led here. The caller gets a 500 and the self-contained page, or an
 *       empty body when it did not ask for HTML.</li>
 *   <li><b>A 4xx Spring answered</b> (an unmapped path, a wrong method, a value that did not convert):
 *       counted at INFO as {@code status404} and so on, what callers ask for (B1), and answered with
 *       that status. A 403 is not counted here: {@code ObservedAccessDeniedHandler} counted it already
 *       under the rule that refused it.</li>
 *   <li><b>A 5xx with no exception</b> (our code called {@code sendError(500)}): counted at WARN as
 *       {@code status500}.</li>
 *   <li><b>A direct request for {@code /error}</b> (no error dispatch, so no status): answered and counted
 *       as a 404.</li>
 *   <li><b>A response already committed</b> (a template that failed midway): counted, and nothing written.</li>
 * </ul>
 *
 * <p>The page depends on no layout and no model, so a failure inside the shared layout cannot fail again
 * while it is being reported.
 */
@Controller
public final class ConsoleErrorController implements ErrorController {

    /** The name when no {@code com.naturalist} frame is on the failure's stack. */
    private static final String OUTSIDE = "outsideNaturalist";

    private static final String PACKAGE = "com.naturalist.";
    private static final String OBSERVABILITY_PACKAGE = "com.naturalist.observability.";
    /** The simple-name prefix the JDK gives the proxy classes it generates. */
    private static final String PROXY_PREFIX = "$Proxy";
    private static final String PAGE = """
            <!doctype html>
            <html lang="en">
            <head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Something went wrong</title></head>
            <body style="font-family: system-ui, sans-serif; max-width: 36rem; margin: 4rem auto; padding: 0 1rem;">
            <h1>Something went wrong</h1>
            <p>The problem is on our side, and it has been noted.</p>
            <p><a href="/">Back to the start</a></p>
            </body>
            </html>
            """;
    private static final String STATUS_PAGE = """
            <!doctype html>
            <html lang="en">
            <head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
            <title>%1$s</title></head>
            <body style="font-family: system-ui, sans-serif; max-width: 36rem; margin: 4rem auto; padding: 0 1rem;">
            <h1>%1$s</h1>
            <p><a href="/">Back to the start</a></p>
            </body>
            </html>
            """;

    private static final Observer observer = Observer.forClass(ConsoleErrorController.class);

    private final ErrorAttributes errorAttributes;

    public ConsoleErrorController(ErrorAttributes errorAttributes) {
        this.errorAttributes = Objects.requireNonNull(errorAttributes, "errorAttributes");
    }

    @RequestMapping("${server.error.path:/error}")
    public void error(HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("error");
        int status = status(request);
        Throwable failure = unwrapped(errorAttributes.getError(new ServletWebRequest(request)));
        boolean clientError = status >= 400 && status < 500;
        if (clientError) {
            if (status != HttpStatus.FORBIDDEN.value()) {
                methodObserver.refused("status" + status).observe(Level.INFO);
            }
        } else if (failure != null) {
            methodObserver.noticeError("unhandled." + origin(failure), failure, Handling.SWALLOWED);
            status = HttpStatus.INTERNAL_SERVER_ERROR.value();
        } else {
            methodObserver.refused("status" + status).observe(Level.WARN);
        }
        if (response.isCommitted()) {
            return;
        }
        String body = failure != null && !clientError ? PAGE : STATUS_PAGE.formatted(reason(status));
        answer(request, response, status, body);
    }

    /**
     * The {@code Class.method} of the first {@code com.naturalist} frame, read from the innermost cause
     * outwards: the root cause was thrown closest to the code that failed, while a wrapper's own stack
     * runs through every filter on the request. The observability kernel's frames are skipped, so a
     * {@code throwWhenInvalid} refusal names the method that refused. A lambda frame names the method
     * that declared it. A JDK proxy's frame (a MyBatis mapper's, generated as {@code $ProxyN} in the
     * mapper's package) names the code base's interface it implements: the generated class's number says
     * nothing and changes between runs. Bounded by the code base.
     */
    private static String origin(Throwable failure) {
        List<Throwable> chain = new ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable link = failure; link != null && seen.add(link); link = link.getCause()) {
            chain.add(link);
        }
        Collections.reverse(chain);
        for (Throwable link : chain) {
            for (StackTraceElement frame : link.getStackTrace()) {
                String className = frame.getClassName();
                if (className.startsWith(PACKAGE) && !className.startsWith(OBSERVABILITY_PACKAGE)
                        && !className.equals(ConsoleErrorController.class.getName())) {
                    String named = proxied(className);
                    return named.substring(named.lastIndexOf('.') + 1) + "." + method(frame.getMethodName());
                }
            }
        }
        return OUTSIDE;
    }

    /**
     * The code base's interface a JDK proxy class implements, or the class name itself when it is not a
     * proxy (or implements none of ours). A proxy class is defined in its interface's class loader,
     * which in this app is the one that loaded this class.
     */
    private static String proxied(String className) {
        if (!className.substring(className.lastIndexOf('.') + 1).startsWith(PROXY_PREFIX)) {
            return className;
        }
        Class<?> type;
        try {
            type = Class.forName(className, false, ConsoleErrorController.class.getClassLoader());
        } catch (ClassNotFoundException notLoadable) {
            observer.noticeError("proxied", "classLoad", notLoadable, Handling.SWALLOWED);
            return className;
        }
        if (!Proxy.isProxyClass(type)) {
            return className;
        }
        return Arrays.stream(type.getInterfaces())
                .map(Class::getName)
                .filter(name -> name.startsWith(PACKAGE))
                .findFirst()
                .orElse(className);
    }

    private static String method(String methodName) {
        if (methodName.startsWith("lambda$")) {
            int end = methodName.indexOf('$', "lambda$".length());
            return end < 0 ? methodName : methodName.substring("lambda$".length(), end);
        }
        return methodName;
    }

    /** Spring's wrapper says only that request processing failed; what failed is its cause. */
    private static Throwable unwrapped(Throwable failure) {
        Throwable current = failure;
        while (current instanceof ServletException && current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    /**
     * The status the container dispatched with. A request with none came to {@code /error} directly,
     * not through an error dispatch: there is nothing at that path, so it is answered 404.
     */
    private static int status(HttpServletRequest request) {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        return code instanceof Integer value ? value : HttpStatus.NOT_FOUND.value();
    }

    private static String reason(int status) {
        HttpStatus known = HttpStatus.resolve(status);
        return known == null ? "Error " + status : status + " " + known.getReasonPhrase();
    }

    private static void answer(HttpServletRequest request, HttpServletResponse response, int status, String body) {
        response.setStatus(status);
        String accept = request.getHeader("Accept");
        if (accept == null || !accept.contains(MediaType.TEXT_HTML_VALUE)) {
            return;
        }
        response.setContentType(MediaType.TEXT_HTML_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        try {
            response.getWriter().write(body);
        } catch (IOException e) {
            observer.noticeError("answer", "responseWrite", e, Handling.SWALLOWED);
        }
    }
}
