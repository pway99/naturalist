package com.naturalist.console.eol;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery.ReleaseStatusQuery;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Objects;

/**
 * Renders {@code /admin/eol-hierarchy}: the release watch's last answer, read-only. It shows whether a newer DH
 * release is published and the commands an operator runs to load and promote it; nothing here starts an import.
 * A status that fails its own invariants is observed and renders as unknown, with nothing dereferenced.
 */
@Controller
public class AdminEolHierarchyController {

    private static final Observer observer = Observer.forClass(AdminEolHierarchyController.class);

    private final ReleaseStatusQuery query;

    AdminEolHierarchyController(ReleaseStatusQuery query) {
        this.query = Objects.requireNonNull(query, "query");
    }

    @GetMapping("/admin/eol-hierarchy")
    String page(Model model) {
        EolReleaseStatus status = query.status();
        boolean valid = !observer.state("page", s -> s.readModel(status, "status")).observe(Level.WARN).isNotValid();
        model.addAttribute("status", valid ? status : null);
        return "admin/eol-hierarchy";
    }
}
