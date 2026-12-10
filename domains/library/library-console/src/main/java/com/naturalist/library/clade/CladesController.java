package com.naturalist.library.clade;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.fieldnotes.render.DescriptionRenderer;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.LibraryNotFound;
import com.naturalist.library.TreeOfLifeQuery;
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
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

@Controller
public class CladesController {

    private static final Observer observer = Observer.forClass(CladesController.class);

    private final TreeOfLifeQuery treeOfLifeQuery;
    private final Catalog catalog;
    private final EntityRefLinker linker;
    private final DescriptionRenderer descriptionRenderer = new DescriptionRenderer(List.of());

    CladesController(Catalog catalog, EntityRefLinker linker, TreeOfLifeQuery treeOfLifeQuery) {
        this.treeOfLifeQuery = Objects.requireNonNull(treeOfLifeQuery, "treeOfLifeQuery");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.linker = Objects.requireNonNull(linker, "linker");
    }

    @GetMapping("/clades")
    String tree(Model model) {
        MethodObserver methodObserver = observer.forMethod("tree");
        TreeOfLifeQuery.CladeTreeNode root = treeOfLifeQuery.tree();
        // the tree is our own vocabulary: an invalid node is a defect, counted, and the tree still renders
        boolean rootValid = !methodObserver.state(i -> i.readModel(root, "root")).observe(Level.WARN).isNotValid();
        model.addAttribute("root", root);
        // the root links to its page only when it has one: an empty database's bare root (EOL's Life) has none
        model.addAttribute("rootLinked", rootValid && treeOfLifeQuery.outline(root.name()).isPresent());
        Optional<CladeView> eukaryota = treeOfLifeQuery.outline(CladeName.of("eukaryota"));
        // a missing root view is a defect too, and the tree still renders without it
        if (!methodObserver.state(i -> i
                .isPresent(eukaryota, "eukaryota")
                .readModelOrNull(eukaryota.orElse(null), "rootView"))
                .observe(Level.WARN)
                .isNotValid()) {
            model.addAttribute("rootView", eukaryota.get());
        }
        return "clades/tree";
    }

    @GetMapping("/clades/{slug}")
    String detail(@PathVariable CladeName slug, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("detail");
        if (methodObserver.arguments(i -> i
                .entityName(slug, "slug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, slug);
        }
        // Insecta is the single class owned by the insects catalog; its
        // tree-of-life page would list only the few insect orders modelled as
        // clades, so send the naturalist to the full catalog instead.
        if (CladeName.of("insecta").equals(slug)) {
            return "redirect:/insects/orders";
        }
        Optional<CladeView> view = treeOfLifeQuery.getByName(slug);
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
        Description subjectDescription = v.subject().description();
        // a clade page without its description renders the rest of the page: counted, our tree to fix
        boolean described = !methodObserver.state(i -> i
                .valueObject(subjectDescription, "description"))
                .observe(Level.WARN)
                .isNotValid();
        String[] description = described ? rendered(subjectDescription) : new String[]{"", "", "", ""};
        model.addAttribute("view", v);
        model.addAttribute("rankLinks", rankLinks(v));
        model.addAttribute("descriptionPreschool", description[0]);
        model.addAttribute("descriptionElementary", description[1]);
        model.addAttribute("descriptionSecondary", description[2]);
        model.addAttribute("descriptionUniversity", description[3]);
        return "clades/detail";
    }

    /**
     * Clade slug → rank-eyebrow URL for the subject and every ranked ancestor clade.
     * The eyebrow bridges into the Linnaean catalog when a taxon exists there,
     * else falls back to the rank-definition concept — see {@link CladeRankLinks}.
     * A plain EOL node is no clade of ours and links out to EOL instead, so it gets no eyebrow.
     */
    private Map<String, String> rankLinks(CladeView v) {
        Map<String, String> links = new HashMap<>();
        Stream.concat(v.ancestry().stream(), Stream.of(v.subject()))
                .filter(step -> step.kind() != CladeStep.Kind.EOL_NODE)
                .filter(step -> step.rank().isPresent())
                .forEach(step -> links.put(NamedValues.value(step.name()),
                        CladeRankLinks.forStep(catalog, linker, NamedValues.value(step.name()), step.rank().get())));
        return links;
    }

    /** The four levels of a checked {@code description}, rendered. */
    private String[] rendered(Description description) {
        return new String[]{
                descriptionRenderer.render(description.preschool()),
                descriptionRenderer.render(description.elementary()),
                descriptionRenderer.render(description.secondary()),
                descriptionRenderer.render(description.university())
        };
    }

    private static String notFound(HttpServletResponse response, Model model, CladeName slug) {
        return LibraryNotFound.page(response, model, "clade", NamedValues.value(slug), "/clades");
    }
}
