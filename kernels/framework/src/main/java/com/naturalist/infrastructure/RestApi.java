package com.naturalist.infrastructure;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marker for a controller of the naturalist app's JSON API (ADR-030 D4): a class in {@code apps/naturalist-rest-api}
 * or a {@code <domain>-rest-api} module that answers under {@code /api/}. The API's problem handling applies to the
 * classes that carry it and to no console controller, so the console's error pages are untouched.
 *
 * <p>Like {@link DomainService} it carries no third-party meta-annotations; a rest-api module pairs it with Spring's
 * own {@code @RestController}. {@code RestApiBoundaryComplianceTest} (management-console) holds every {@code /api/}
 * controller to it.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface RestApi {
}
