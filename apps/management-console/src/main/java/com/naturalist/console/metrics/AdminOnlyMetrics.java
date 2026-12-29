package com.naturalist.console.metrics;

import com.naturalist.arachnids.ArachnidRedescribeController;
import com.naturalist.console.admin.AdminAccountsController;
import com.naturalist.console.admin.AdminCatalogController;
import com.naturalist.console.admin.AdminDomainServicesController;
import com.naturalist.console.admin.AdminResilienceController;
import com.naturalist.console.eol.AdminEolHierarchyController;
import com.naturalist.console.eol.AdminEolPageBackfillController;
import com.naturalist.ecology.console.PhotoReviewController;
import com.naturalist.insects.InsectRedescribeController;
import com.naturalist.library.site.ReferenceSitesController;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.plants.PlantRedescribeController;
import com.naturalist.usage.UsageController;
import com.naturalist.vertebrates.VertebrateRedescribeController;

import java.util.List;

/**
 * The admin console's own traffic, which {@code /metrics} shows only to {@code ROLE_ADMIN}: every
 * request to an {@code /admin/} page, and every observation the controllers serving those pages
 * make. Hidden in the store's query itself, so the charts, the series table and the filter values
 * all leave it out. Observations an admin action causes in shared code (an account command, say)
 * carry no mark of who asked and stay visible.
 */
final class AdminOnlyMetrics {

    /** The path every admin page is served under; {@code SecurityConfiguration} gates it to ADMIN. */
    static final String ADMIN_URI_PREFIX = "/admin/";

    /**
     * The controllers serving {@code /admin/} pages. {@code AdminOnlyMetricsTest} fails when a
     * controller mapped under {@code /admin/} is missing here.
     */
    static final List<Class<?>> ADMIN_CONTROLLERS = List.of(
            AdminAccountsController.class,
            AdminCatalogController.class,
            AdminDomainServicesController.class,
            AdminEolHierarchyController.class,
            AdminEolPageBackfillController.class,
            AdminResilienceController.class,
            ArachnidRedescribeController.class,
            InsectRedescribeController.class,
            PhotoReviewController.class,
            PlantRedescribeController.class,
            ReferenceSitesController.class,
            UsageController.class,
            VertebrateRedescribeController.class);

    private static final Observer observer = Observer.forClass(AdminOnlyMetrics.class);

    private AdminOnlyMetrics() {
    }

    /**
     * The question with the admin console's traffic left out of its source. A missing or invalid
     * question is observed and handed back as it is: the store's adapter answers it unanswered, and
     * the metrics path degrades rather than throws.
     */
    static MetricsCriteria hide(MetricsCriteria criteria) {
        boolean invalid = observer.arguments("hide", i -> i
                .criteria(criteria, "criteria"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return criteria;
        }
        return switch (criteria.source()) {
            case REQUESTS -> criteria.hiding("uri", ADMIN_URI_PREFIX);
            case OBSERVATIONS -> {
                MetricsCriteria hidden = criteria;
                for (Class<?> controller : ADMIN_CONTROLLERS) {
                    hidden = hidden.hiding(MeterNames.CLASS, controller.getSimpleName());
                }
                yield hidden;
            }
        };
    }
}
