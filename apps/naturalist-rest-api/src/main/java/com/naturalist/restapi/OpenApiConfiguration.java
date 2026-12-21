package com.naturalist.restapi;

import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * How the API's OpenAPI document is written (ADR-030 D5): records' fields are {@code required} unless
 * {@code @Nullable} ({@link RecordNullability}), every operation may answer a problem, and nothing in the document
 * depends on the host or port it was fetched from, so the committed copy stays byte-stable. The document is served
 * at {@code /v3/api-docs/naturalist} only where {@code springdoc.api-docs.enabled} is on: the app turns it off, and
 * {@code OpenApiDocumentTest} on.
 */
@Configuration
public class OpenApiConfiguration {

    /**
     * The schema of the problem shape: Spring's {@code ProblemDetail}, which springdoc describes because
     * {@link ApiProblems} answers with it.
     */
    static final String PROBLEM = "ProblemDetail";

    @Bean
    RecordNullability recordNullability() {
        return new RecordNullability();
    }

    /** The document's group, and the paths it describes: the API's routes, never a console route. */
    static final String GROUP = "naturalist";

    @Bean
    GroupedOpenApi naturalistApi() {
        return GroupedOpenApi.builder()
                .group(GROUP)
                .pathsToMatch("/api/v1/**")
                .addOpenApiCustomizer(customizer())
                .build();
    }

    private static OpenApiCustomizer customizer() {
        return api -> {
            api.info(new Info().title("Naturalist API").version("v1")
                    .description("The JSON API the naturalist app calls (ADR-030)."));
            api.servers(List.of(new Server().url("/")));
            ApiResponse problem = new ApiResponse()
                    .description("A problem (RFC 9457): the route refused the call, or failed.")
                    .content(new Content().addMediaType("application/problem+json",
                            new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM))));
            if (api.getPaths() == null) return;
            api.getPaths().values().forEach(path -> path.readOperations()
                    .forEach(operation -> operation.getResponses().addApiResponse("default", problem)));
        };
    }
}
