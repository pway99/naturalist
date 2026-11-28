package com.naturalist.library.citation;

import com.naturalist.authority.Citation;
import com.naturalist.data.PageRequest;
import com.naturalist.library.CitationQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Comparator;
import java.util.List;

@Controller
class CitationsController {

    private static final Observer observer = Observer.forClass(CitationsController.class);

    private final CitationQuery citationQuery;

    CitationsController(CitationQuery citationQuery) {
        observer.arguments("constructor", i -> i.notNull(citationQuery, "citationQuery")).throwWhenInvalid();
        this.citationQuery = citationQuery;
    }

    @GetMapping("/citations")
    String list(Model model) {
        List<Citation> citations = citationQuery
                .findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE))
                .content().stream()
                // a list answers what it can: an invalid stored citation is counted and left out
                .filter(citation -> !observer.state("list", i -> i
                        .observable(citation, "citation"))
                        .observe(Level.WARN)
                        .isNotValid())
                .sorted(Comparator.comparing(Citation::title))
                .toList();
        model.addAttribute("citations", citations);
        return "citations/list";
    }
}
