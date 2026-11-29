package com.naturalist.usage;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Objects;

/**
 * Renders {@code /admin/usage} — the identification-budget monitoring surface. A
 * thin read of the usage ports ({@link UsageQuery} for display, {@link UsageCommand}
 * for acknowledge) plus the configured {@link WarningPercent}, with every display
 * decision (gauge colour) computed here so the template stays logic-free.
 *
 * <p>Lives in {@code usage-console} and depends only on {@code usage-api}: it takes
 * the warning threshold as the injected {@link WarningPercent} value object (the app's
 * {@code UsageConfiguration} supplies that bean) rather than the app-level
 * {@code UsageProperties}, so the console never reaches into the composition root. The
 * {@code /admin/usage} route is secured app-side; this controller carries no security.
 */
@Controller
public class UsageController {

    /** The query value the dashboard reads to say an alert was not acknowledged. */
    static final String NOT_ACKNOWLEDGED = "alert-not-acknowledged";

    private static final Observer observer = Observer.forClass(UsageController.class);

    private final UsageQuery usageQuery;
    private final UsageCommand usageCommand;
    private final WarningPercent warningPercent;

    UsageController(UsageQuery usageQuery, UsageCommand usageCommand, WarningPercent warningPercent) {
        this.usageQuery = Objects.requireNonNull(usageQuery, "usageQuery");
        this.usageCommand = Objects.requireNonNull(usageCommand, "usageCommand");
        this.warningPercent = Objects.requireNonNull(warningPercent, "warningPercent");
    }

    @GetMapping("/admin/usage")
    String usage(@RequestParam(name = "error", required = false) String error, Model model) {
        MethodObserver methodObserver = observer.forMethod("usage");
        UsageSnapshot snapshot = usageQuery.snapshot();
        // a warning percent that does not hold is counted and the gauges are left off; the startup check is the gate,
        // this is the guard
        boolean warningHolds = !methodObserver.state(s -> s
                .valueObject(warningPercent, "warningPercent"))
                .observe(Level.WARN)
                .isNotValid();

        model.addAttribute("alerts", validAlerts(methodObserver));
        if (methodObserver.state(s -> s.readModel(snapshot, "snapshot"))
                .observe(Level.WARN)
                .isNotValid()) {
            // Nothing of a snapshot that does not hold is shown: no gauges, no per-user rows.
            model.addAttribute("snapshot", new UsageSnapshot(0, 0, 0, 0, List.of()));
            model.addAttribute("gauges", List.of());
            model.addAttribute("snapshotUnavailable", true);
        } else {
            model.addAttribute("snapshot", snapshot);
            model.addAttribute("gauges", warningHolds
                    ? List.of(
                    gauge("Daily", snapshot.dailyUsed(), snapshot.dailyLimit(), warningPercent.value()),
                    gauge("Monthly", snapshot.monthlyUsed(), snapshot.monthlyLimit(), warningPercent.value()))
                    : List.of());
        }
        model.addAttribute("notAcknowledged", NOT_ACKNOWLEDGED.equals(error));
        return "admin/usage";
    }

    @GetMapping(value = "/admin/usage.json", produces = "application/json")
    @ResponseBody
    UsageReport report() {
        MethodObserver methodObserver = observer.forMethod("report");
        UsageSnapshot snapshot = usageQuery.snapshot();
        methodObserver.state(s -> s.readModel(snapshot, "snapshot")).observe(Level.WARN);
        return new UsageReport(snapshot, validAlerts(methodObserver));
    }

    /**
     * Acknowledges the alert the path names. A path that is not an alert id, or an alert the command refuses (unknown,
     * or invalid in the store), is answered on the dashboard with "not acknowledged". The command counts its own
     * refusal; the edge counts only the id it could not read.
     */
    @PostMapping("/admin/usage/alerts/{id}/ack")
    String acknowledge(@PathVariable(required = false) UsageAlertId id) {
        // an id whose text does not read converts to null: required = false lets it reach this check
        if (observer.arguments("acknowledge", i -> i
                .entityId(id, "id"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/admin/usage?error=" + NOT_ACKNOWLEDGED;
        }
        try {
            usageCommand.acknowledge(id);
        } catch (InvariantViolationException notAcknowledgeable) {
            return "redirect:/admin/usage?error=" + NOT_ACKNOWLEDGED;
        }
        return "redirect:/admin/usage";
    }

    /**
     * The active alerts that observe valid; each invalid one is counted at WARN and left off the page. A missing list is
     * counted at WARN and read as no alerts.
     */
    private List<UsageAlert> validAlerts(MethodObserver methodObserver) {
        List<UsageAlert> alerts = usageQuery.activeAlerts();
        if (methodObserver.state(s -> s.notNull(alerts, "alerts"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return alerts.stream()
                .filter(alert -> !methodObserver.state(s -> s.observable(alert, "alert"))
                        .observe(Level.WARN)
                        .isNotValid())
                .toList();
    }

    private static Gauge gauge(String label, Integer used, Integer limit, Integer warningPercent) {
        String state;
        if (used >= limit) {
            state = "red";
        } else if (used >= UsagePolicy.warningThreshold(limit, warningPercent)) {
            state = "amber";
        } else {
            state = "green";
        }
        return new Gauge(label, used, limit, state);
    }

    public record Gauge(String label, Integer used, Integer limit, String state) {
    }

    public record UsageReport(UsageSnapshot usage, List<UsageAlert> alerts) {
    }
}
