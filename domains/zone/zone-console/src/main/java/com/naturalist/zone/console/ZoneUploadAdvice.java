package com.naturalist.zone.console;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Answers a {@code /zones} request that went over the multipart caps with the "too large" page. The container refuses
 * such a request while the dispatcher resolves the multipart body, before any controller is chosen, so only an
 * exception resolver can answer it.
 *
 * <p>This is a resolver of its own, ahead of the controller-advice resolver (order -1: the advice resolver sits at 0), rather than a second
 * {@code @ControllerAdvice}: Spring takes the first advice that handles the exception and does not try the next one
 * when it rethrows, so a zone advice that declined the journal's paths would starve the journal's own advice (and the
 * other way round). A resolver that returns {@code null} for any other request leaves that request to the resolvers
 * after it, the journal's advice among them, unchanged.
 */
@Component
@Order(-1)
public class ZoneUploadAdvice implements HandlerExceptionResolver {

    private static final Observer observer = Observer.forClass(ZoneUploadAdvice.class);

    @Override
    public @Nullable ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
                                                   @Nullable Object handler, Exception exception) {
        if (!(exception instanceof MaxUploadSizeExceededException) || !zonesPath(request)) {
            return null;
        }
        // the caller's request was over the cap: the naturalist is told to send fewer photos
        observer.refused("resolveException", "requestWithinCap").observe(Level.INFO);
        response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        return new ModelAndView("zone/too-large");
    }

    /** The request's path below the context path, so a deployment under a prefix still matches. */
    private static boolean zonesPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        String path = uri != null && context != null && uri.startsWith(context) ? uri.substring(context.length()) : uri;
        return path != null && (path.equals("/zones") || path.startsWith("/zones/"));
    }
}
