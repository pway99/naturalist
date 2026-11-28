package com.naturalist.library.clade;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.clades.Clade;
import com.naturalist.fieldnotes.Description;
import com.naturalist.fieldnotes.render.DescriptionRenderer;
import com.naturalist.library.CladeQuery;
import com.naturalist.library.CladeView;
import com.naturalist.library.LibraryNotFound;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

@Controller
public class CladesController {

    private static final Observer observer = Observer.forClass(CladesController.class);

    private final CladeQuery cladeQuery;
    private final Catalog catalog;
    private final EntityRefLinker linker;
    private final DescriptionRenderer descriptionRenderer = new DescriptionRenderer(List.of());

    CladesController(Catalog catalog, EntityRefLinker linker, CladeQuery cladeQuery) {
        observer.arguments("constructor", i -> i
                .notNull(catalog, "catalog")
                .notNull(linker, "linker")
                .notNull(cladeQuery, "cladeQuery"))
                .throwWhenInvalid();
        this.cladeQuery = cladeQuery;
        this.catalog = catalog;
        this.linker = linker;
    }

    @GetMapping("/clades")
    String tree(Model model) {
        model.addAttribute("root", cladeQuery.tree());
        Optional<CladeView> eukaryota = cladeQuery.getBySlug("eukaryota");
        // the root is our own vocabulary: a missing one is a defect, and the tree still renders without it
        if (!observer.state("tree", i -> i
                .isPresent(eukaryota, "eukaryota")
                .readModelOrNull(eukaryota.orElse(null), "rootView"))
                .observe(Level.WARN)
                .isNotValid()) {
            model.addAttribute("rootView", eukaryota.get());
        }
        return "clades/tree";
    }

    @GetMapping("/clades/{slug}")
    String detail(@PathVariable String slug, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("detail");
        if (methodObserver.arguments(i -> i
                .kebabFormat(slug, "slug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, slug);
        }
        // Insecta is the single class owned by the insects catalog; its
        // tree-of-life page would list only the few insect orders modelled as
        // clades, so send the naturalist to the full catalog instead.
        if ("insecta".equals(slug)) {
            return "redirect:/insects/orders";
        }
        Optional<CladeView> view = cladeQuery.getBySlug(slug);
        if (methodObserver.state(i -> i
                .isPresent(view, "knownSlug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, slug);
        }
        CladeView v = view.get();
        if (methodObserver.state(i -> i
                .readModel(v, "view"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the tree holds it, but the view built from it is invalid: counted to fix, answered as not found
            return notFound(response, model, slug);
        }
        String[] description = findCladeDescription(slug);
        model.addAttribute("view", v);
        model.addAttribute("rankLinks", rankLinks(v));
        model.addAttribute("descriptionPreschool", description[0]);
        model.addAttribute("descriptionElementary", description[1]);
        model.addAttribute("descriptionSecondary", description[2]);
        model.addAttribute("descriptionUniversity", description[3]);
        return "clades/detail";
    }

    /**
     * Clade slug → rank-eyebrow URL for the subject and every ranked ancestor.
     * The eyebrow bridges into the Linnaean catalog when a taxon exists there,
     * else falls back to the rank-definition concept — see {@link CladeRankLinks}.
     */
    private Map<String, String> rankLinks(CladeView v) {
        Map<String, String> links = new HashMap<>();
        Stream.concat(v.ancestry().stream(), Stream.of(v.subject()))
                .filter(step -> step.rank().isPresent())
                .forEach(step -> links.put(step.cladeSlug(),
                        CladeRankLinks.forStep(catalog, linker, step.cladeSlug(), step.rank().get())));
        return links;
    }

    /**
     * Resolves the four-level description for a clade by its slug.
     * Clade descriptions live on the Clade sealed permits in the clades kernel,
     * accessed indirectly through the kernel's static API.
     */
    private String[] findCladeDescription(String slug) {
        Optional<Clade> found = Clade.find(slug);
        // a guard: every CladeView slug names a kernel Clade, so this fails only if that contract breaks
        if (observer.state("findCladeDescription", i -> i
                .isPresent(found, "cladeKnown"))
                .observe(Level.WARN)
                .isNotValid()) {
            return new String[]{"", "", "", ""};
        }
        Description description = found.get().description();
        return new String[]{
                descriptionRenderer.render(description.preschool()),
                descriptionRenderer.render(description.elementary()),
                descriptionRenderer.render(description.secondary()),
                descriptionRenderer.render(description.university())
        };
    }

    private static String notFound(HttpServletResponse response, Model model, String slug) {
        return LibraryNotFound.page(response, model, "clade", slug, "/clades");
    }
}
