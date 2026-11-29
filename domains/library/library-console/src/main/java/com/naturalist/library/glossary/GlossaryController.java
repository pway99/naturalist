package com.naturalist.library.glossary;

import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.GlossaryTerm;
import com.naturalist.library.GlossaryTermName;
import com.naturalist.library.GlossaryTermQuery;
import com.naturalist.library.LibraryNotFound;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Controller
class GlossaryController {

    private static final Observer observer = Observer.forClass(GlossaryController.class);

    private final GlossaryTermQuery glossaryTermQuery;

    GlossaryController(GlossaryTermQuery glossaryTermQuery) {
        this.glossaryTermQuery = Objects.requireNonNull(glossaryTermQuery, "glossaryTermQuery");
    }

    @GetMapping("/glossary")
    String list(Model model) {
        List<GlossaryTerm> terms = glossaryTermQuery
                .findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE))
                .content().stream()
                // a list answers what it can: an invalid stored term is counted and left out
                .filter(term -> !observer.state("list", i -> i
                        .observable(term, "term"))
                        .observe(Level.WARN)
                        .isNotValid())
                .sorted(Comparator.comparing(GlossaryTerm::term, String.CASE_INSENSITIVE_ORDER))
                .toList();
        model.addAttribute("terms", terms);
        return "glossary/list";
    }

    @GetMapping("/glossary/{slug}")
    String detail(@PathVariable("slug") GlossaryTermName name, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("detail");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name);
        }
        Optional<GlossaryTerm> term = glossaryTermQuery.getByName(name);
        if (methodObserver.state(i -> i
                .isPresent(term, "knownTerm"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name);
        }
        if (methodObserver.state(i -> i
                .observable(term.get(), "term"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the library holds it, but the stored record is invalid: counted to fix, answered as not found
            return notFound(response, model, name);
        }
        model.addAttribute("term", term.get());
        return "glossary/detail";
    }

    private static String notFound(HttpServletResponse response, Model model, GlossaryTermName name) {
        return LibraryNotFound.page(response, model, "glossary term", NamedValues.value(name), "/glossary");
    }
}
