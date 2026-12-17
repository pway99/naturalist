package com.naturalist.console.eol;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Objects;

/**
 * {@code POST /admin/eol/pages/backfill}, admin only (as all of {@code /admin/**}): gives every catalogued insect,
 * plant and arachnid rank without an EOL page the page EOL places it on, then returns to {@code /admin/catalog}, whose
 * button starts it, with what it did.
 */
@Controller
public class AdminEolPageBackfillController {

    private final EolPageBackfill backfill;

    AdminEolPageBackfillController(EolPageBackfill backfill) {
        this.backfill = Objects.requireNonNull(backfill, "backfill");
    }

    @PostMapping("/admin/eol/pages/backfill")
    String backfill(RedirectAttributes redirect) {
        EolPageBackfill.Report report = backfill.backfill();
        redirect.addFlashAttribute("backfill", report.written() + " pages written, " + report.unplaced()
                + " ranks EOL does not place, " + report.held() + " pages another rank holds, "
                + report.failed() + " writes failed.");
        return "redirect:/admin/catalog";
    }
}
