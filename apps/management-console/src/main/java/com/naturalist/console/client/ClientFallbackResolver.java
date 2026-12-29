package com.naturalist.console.client;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.resource.ResourceResolver;
import org.springframework.web.servlet.resource.ResourceResolverChain;

import java.util.List;

/**
 * Answers the client's {@code index.html} for a path under {@code /app} that names a route of the client rather than a
 * file, so a deep link survives a refresh. A file that exists is served as it is; a missing file is still a 404, so a
 * broken asset link is never answered with a page. The handler this resolver sits in is registered for {@code /app/**}
 * only, so it can never answer for {@code /api/**} or a console path (design, "Serving and routing").
 */
final class ClientFallbackResolver implements ResourceResolver {

    /** SvelteKit's own directory: every path under it is a file, never a route. */
    private static final String APP_DIRECTORY = "_app/";

    private final Resource index;

    ClientFallbackResolver(Resource index) {
        this.index = index;
    }

    @Override
    public @Nullable Resource resolveResource(@Nullable HttpServletRequest request, String requestPath,
                                              List<? extends Resource> locations, ResourceResolverChain chain) {
        Resource file = chain.resolveResource(request, requestPath, locations);
        if (file != null) {
            return file;
        }
        return isRoute(requestPath) ? index : null;
    }

    @Override
    public @Nullable String resolveUrlPath(String resourcePath, List<? extends Resource> locations,
                                           ResourceResolverChain chain) {
        return chain.resolveUrlPath(resourcePath, locations);
    }

    /** A route's last segment has no extension: {@code insects/papilio-troilus} is a route, {@code favicon.png} a file. */
    private static boolean isRoute(String requestPath) {
        if (requestPath.startsWith(APP_DIRECTORY)) {
            return false;
        }
        String lastSegment = requestPath.substring(requestPath.lastIndexOf('/') + 1);
        return !lastSegment.contains(".");
    }
}
