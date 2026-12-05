package com.naturalist.console.metrics;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link AdminOnlyMetrics#ADMIN_CONTROLLERS} names exactly the controllers the running app maps
 * under {@code /admin/}: a new admin page whose controller is missing there would show its
 * observations to every signed-in naturalist on {@code /metrics}.
 */
@SpringBootTest
class AdminOnlyMetricsTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    @Test
    void adminControllersAreExactlyThoseMappedUnderAdmin() {
        Set<String> mapped = new TreeSet<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mappings.getHandlerMethods().entrySet()) {
            boolean admin = entry.getKey().getPatternValues().stream()
                    .anyMatch(pattern -> pattern.startsWith(AdminOnlyMetrics.ADMIN_URI_PREFIX));
            if (admin) {
                mapped.add(entry.getValue().getBeanType().getName());
            }
        }

        Set<String> listed = new TreeSet<>();
        for (Class<?> controller : AdminOnlyMetrics.ADMIN_CONTROLLERS) {
            listed.add(controller.getName());
        }
        assertThat(listed).isEqualTo(mapped);
    }
}
