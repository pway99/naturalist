package com.naturalist.library.concept;

import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.fieldnotes.render.DescriptionRenderer;
import com.naturalist.library.Concept;
import com.naturalist.library.ConceptName;
import com.naturalist.library.ConceptQuery;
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
class ConceptsController {

    private static final Observer observer = Observer.forClass(ConceptsController.class);

    private final ConceptQuery conceptQuery;
    private final DescriptionRenderer descriptionRenderer = new DescriptionRenderer(List.of());

    ConceptsController(ConceptQuery conceptQuery) {
        this.conceptQuery = Objects.requireNonNull(conceptQuery, "conceptQuery");
    }

    @GetMapping("/concepts")
    String list(Model model) {
        List<Concept> concepts = conceptQuery
                .findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE))
                .content().stream()
                // a list answers what it can: an invalid stored concept is counted and left out
                .filter(concept -> !observer.state("list", i -> i
                        .observable(concept, "concept"))
                        .observe(Level.WARN)
                        .isNotValid())
                .sorted(Comparator.comparing(Concept::title))
                .toList();
        model.addAttribute("concepts", concepts);
        return "concepts/list";
    }

    @GetMapping("/concepts/{slug}")
    String detail(@PathVariable("slug") ConceptName name, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("detail");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name);
        }
        Optional<Concept> concept = conceptQuery.getByName(name);
        if (methodObserver.state(i -> i
                .isPresent(concept, "knownConcept"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name);
        }
        Concept c = concept.get();
        if (methodObserver.state(i -> i
                .observable(c, "concept"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the library holds it, but the stored record is invalid: counted to fix, answered as not found
            return notFound(response, model, name);
        }
        Description description = c.description();
        model.addAttribute("concept", c);
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
        return "concepts/detail";
    }

    private static String notFound(HttpServletResponse response, Model model, ConceptName name) {
        return LibraryNotFound.page(response, model, "concept", NamedValues.value(name), "/concepts");
    }
}
