package com.naturalist.usage;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.ui.ExtendedModelMap;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A warning percent that does not hold (the app's startup check is the gate; this is the guard behind it) is counted
 * at WARN and the dashboard renders without gauges, instead of failing every request.
 */
class UsageControllerWarningPercentTest {

    @RegisterExtension
    static final NaturalistTestExtension database = NaturalistTestExtension.create();

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void usage_warningPercentOutOfRange_showsNoGauges_andIsCountedAtWarn() {
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller(new WarningPercent(101)).usage(null, model);

        assertThat(view).isEqualTo("admin/usage");
        assertThat((List<?>) model.getAttribute("gauges")).isEmpty();
        assertThat(model.getAttribute("snapshotUnavailable")).as("the snapshot itself still holds").isNull();
        assertThat(database.counts().violationsUnder("UsageController.usage.warningPercent")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void usage_nullWarningPercent_showsNoGauges_andIsCounted() {
        ExtendedModelMap model = new ExtendedModelMap();

        controller(new WarningPercent(null)).usage(null, model);

        assertThat((List<?>) model.getAttribute("gauges")).isEmpty();
        assertThat(database.counts().violationsUnder("UsageController.usage.warningPercent")).hasSize(1);
    }

    @Test
    void usage_validWarningPercent_showsBothGauges_andCountsNothing() {
        ExtendedModelMap model = new ExtendedModelMap();

        controller(new WarningPercent(80)).usage(null, model);

        assertThat((List<?>) model.getAttribute("gauges")).hasSize(2);
        assertThat(database.counts().violationsUnder("UsageController.usage")).isEmpty();
    }

    private static UsageController controller(WarningPercent warningPercent) {
        UsagesTestContext context = UsagesTestContext.create(database, 80, CLOCK);
        return new UsageController(context.usageQuery(), context.usageCommand(), warningPercent);
    }
}
