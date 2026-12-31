package com.naturalist.console.eol;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

/**
 * {@code POST /admin/eol/pages/backfill}, admin only (as all of {@code /admin/**}): gives every catalogued insect,
 * plant, arachnid and vertebrate rank without an EOL page the page EOL places it on, then returns to {@code /admin/catalog}, whose
 * button starts it, with what it did. Before the first EOL import there is nothing to place a rank on: that is counted at
 * INFO ({@code currentRelease}) and said on the same page, and the backfill does not start.
 */
@Controller
public class AdminEolPageBackfillController {

    private static final Observer observer = Observer.forClass(AdminEolPageBackfillController.class);

    private final EolPageBackfill backfill;
    private final EolHierarchyQuery hierarchy;

    AdminEolPageBackfillController(EolPageBackfill backfill, EolHierarchyQuery hierarchy) {
        this.backfill = backfill;
        this.hierarchy = hierarchy;
    }

    @PostMapping("/admin/eol/pages/backfill")
    String backfill(RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("backfill");
        Optional<EolHierarchyRelease> current = hierarchy.releases().current()
                .filter(methodObserver.validState(Level.WARN, (s, release) -> s.namedEntity(release, "release")));
        methodObserver.state(s -> s
                .isPresent(current, "currentRelease"))
                .observe(Level.INFO);
        redirect.addFlashAttribute("backfill", current
                .map(release -> notice(backfill.backfill(release)))
                .orElse("No usable EOL hierarchy release is imported, so no page was written."));
        return "redirect:/admin/catalog";
    }

    private static String notice(EolPageBackfill.Report report) {
        return report.written() + " pages written, " + report.unplaced()
                + " ranks EOL does not place, " + report.held() + " pages another rank holds, "
                + report.failed() + " writes failed.";
    }
}
