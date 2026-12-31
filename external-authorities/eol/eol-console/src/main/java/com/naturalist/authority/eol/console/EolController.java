package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolNameMatch;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.authority.eol.hierarchy.EolSearchName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.traits.EolAttribution;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolResource;
import com.naturalist.authority.eol.traits.EolResourceName;
import com.naturalist.authority.eol.traits.EolTerm;
import com.naturalist.authority.eol.traits.EolTermName;
import com.naturalist.authority.eol.traits.EolTrait;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.AttributionCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.authority.eol.traits.EolTraitRelease;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.CladeView;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;

/**
 * The EOL browser: EOL's taxa from the Dynamic Hierarchy and their TraitBank facts, each fact with its attribution.
 * Read-only and public, like the catalogue.
 * <p>
 * Each page reads a fixed number of times whatever it shows: the names its facts need come from one read of terms
 * and one of pages ({@link EolTaxonPages}). A path variable or parameter that is not a valid value, or a valid one
 * with nothing behind it, is counted at INFO and answered with the not-found page and a 404 (B1). A row read back
 * invalid is counted at WARN and left out; the one subject of a page read back invalid is answered as not found.
 */
@Controller
@RequestMapping("/eol")
public class EolController {

    private static final Observer observer = Observer.forClass(EolController.class);

    private final EolHierarchyQuery hierarchy;
    private final EolTraitQuery traits;
    private final TreeOfLifeQuery treeOfLife;
    private final EolTaxonPages pages;

    EolController(EolHierarchyQuery hierarchy, EolTraitQuery traits, TreeOfLifeQuery treeOfLife) {
        this.hierarchy = hierarchy;
        this.traits = traits;
        this.treeOfLife = treeOfLife;
        this.pages = new EolTaxonPages(hierarchy, traits);
    }

    /** The lookup form, and the releases each half of EOL is read from; an invalid release reads as none. */
    @GetMapping
    String index(Model model) {
        MethodObserver methodObserver = observer.forMethod("index");
        Optional<EolHierarchyRelease> hierarchyRelease = hierarchy.releases().current()
                .filter(methodObserver.validState(Level.WARN, (i, release) -> i
                        .namedEntity(release, "hierarchyRelease")));
        Optional<EolTraitRelease> traitRelease = traits.releases().current()
                .filter(methodObserver.validState(Level.WARN, (i, release) -> i
                        .namedEntity(release, "traitRelease")));
        model.addAttribute("hierarchyRelease", hierarchyRelease.orElse(null));
        model.addAttribute("traitRelease", traitRelease.orElse(null));
        return "eol/index";
    }

    @GetMapping("/pages/{pageId}")
    String taxon(@PathVariable(required = false) EolPageId pageId,
                 @RequestParam(defaultValue = "0") Integer page, Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("taxon");
        if (methodObserver.arguments(i -> i
                .namedValue(pageId, "pageId"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "No EOL page", "/eol");
        }
        Optional<EolTaxon> found = hierarchy.taxa().byPageId(pageId);
        if (methodObserver.state(i -> i
                .isPresent(found, "taxonFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return unplaced(pageId, model, response);
        }
        EolTaxon taxon = found.get();
        if (methodObserver.state(i -> i
                .namedEntity(taxon, "taxon"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, "No EOL page " + NamedValues.value(pageId), "/eol");
        }
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        EolLineage lineage = hierarchy.taxa().lineage(taxon.name())
                .filter(methodObserver.validState(Level.WARN, (i, read) -> i
                        .readModel(read, "lineage")))
                .orElse(null);
        Page<EolTaxon> childRows = hierarchy.taxa().children(taxon.name(), request);
        Page<EolTaxon> children = methodObserver.state(s -> s.valueObject(childRows, "childPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(childRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "child"))))
                .otherwise(() -> Pages.empty(request));
        EolPageTraits facts = traits.pageTraits().forPage(pageId)
                .filter(methodObserver.validState(Level.WARN, (i, read) -> i
                        .readModel(read, "pageTraits")))
                .orElse(null);
        List<EolPageTraits.Entry> entries = facts == null ? List.of() : facts.groups().stream()
                .flatMap(group -> group.first().stream())
                .toList();
        EolTaxonPage view = new EolTaxonPage(taxon, lineage, lineage == null ? null : contextBar(lineage),
                children, facts,
                EolNames.of(facts == null ? Map.of() : facts.terms(), pages.pages(entries)));
        if (methodObserver.state(i -> i
                .readModel(view, "view"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, "No EOL page " + NamedValues.value(pageId), "/eol");
        }
        model.addAttribute("view", view);
        return "eol/taxon";
    }

    /**
     * A page the hierarchy does not hold: its facts alone, since EOL keeps facts under pages outside its hierarchy; one
     * without facts either is a 404.
     */
    private String unplaced(EolPageId pageId, Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("unplaced");
        String missing = "No EOL page " + NamedValues.value(pageId);
        Optional<EolPageTraits> facts = traits.pageTraits().forPage(pageId);
        if (methodObserver.state(i -> i
                .isPresent(facts, "factsFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, missing, "/eol");
        }
        EolPageTraits read = facts.get();
        if (methodObserver.state(i -> i
                .readModel(read, "pageTraits"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, missing, "/eol");
        }
        List<EolPageTraits.Entry> entries = read.groups().stream()
                .flatMap(group -> group.first().stream())
                .toList();
        EolUnplacedPage view = new EolUnplacedPage(read, EolNames.of(read.terms(), pages.pages(entries)));
        if (methodObserver.state(i -> i
                .readModel(view, "view"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, missing, "/eol");
        }
        model.addAttribute("view", view);
        return "eol/unplaced";
    }

    /**
     * The clade and rank rows over {@code lineage}, as the tree of life lays our clades on it; null, counted at WARN,
     * when the view it answers fails its own invariants: the page renders without the rows.
     */
    private @Nullable EolContextBar contextBar(EolLineage lineage) {
        CladeView tree = treeOfLife.outlineOf(lineage);
        if (observer.state("contextBar", i -> i
                .readModel(tree, "tree"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return EolContextBar.of(tree);
    }

    /**
     * Every fact of one kind on a page, own first; {@code term} is the predicate's slug. A page the hierarchy does not
     * hold shows its facts too, and is a 404 when it has none of that kind.
     */
    @GetMapping("/pages/{pageId}/traits/{term}")
    String facts(@PathVariable(required = false) EolPageId pageId, @PathVariable EolTermName term,
                 @RequestParam(defaultValue = "0") Integer page, Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("facts");
        if (methodObserver.arguments(i -> i
                .namedValue(pageId, "pageId")
                .entityName(term, "term"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "No such EOL facts", "/eol");
        }
        String back = "/eol/pages/" + NamedValues.value(pageId);
        Optional<EolTaxon> found = hierarchy.taxa().byPageId(pageId);
        Optional<EolTerm> predicate = traits.terms().getByName(term);
        if (methodObserver.state(i -> i
                .isPresent(predicate, "termFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "No such EOL facts", found.isPresent() ? back : "/eol");
        }
        EolTaxon taxon = found.orElse(null);
        // a stored taxon or term that fails its invariants is our own data out of step
        if (methodObserver.state(i -> i
                .namedEntityOrNull(taxon, "taxon")
                .namedEntity(predicate.get(), "predicate"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, "No such EOL facts", "/eol");
        }
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<EolTrait> traitRows = traits.traits().forPage(pageId, predicate.get().uri(), request);
        Page<EolTrait> read = methodObserver.state(s -> s.valueObject(traitRows, "traitPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(traitRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "trait"))))
                .otherwise(() -> Pages.empty(request));
        if (taxon == null && methodObserver.state(i -> i
                .notEmpty(read.content(), "factsFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "No such EOL facts", "/eol");
        }
        AttributionCollection attributions = read.content().isEmpty()
                ? AttributionCollection.empty()
                : traits.traits().attributions(TraitCollection.of(read.content()));
        List<EolPageTraits.Entry> entries = new ArrayList<>();
        for (EolTrait trait : read.content()) {
            Optional<EolAttribution> attribution = attributions.forTrait(trait.name());
            // a fact is never shown without its attribution
            if (methodObserver.state(i -> i
                    .isPresent(attribution, "attributionFound"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            EolPageId inheritedFrom = pageId.equals(trait.page()) ? null : trait.page();
            entries.add(new EolPageTraits.Entry(trait, inheritedFrom, attribution.get()));
        }
        Page<EolPageTraits.Entry> facts = new Page<>(entries, read.pageNumber(), read.pageSize(),
                read.pagesAheadKnown(), read.moreBeyondLookahead());
        EolFactsPage view = new EolFactsPage(pageId, taxon, predicate.get(), facts,
                EolNames.of(pages.terms(entries), pages.pages(entries)));
        if (methodObserver.state(i -> i
                .readModel(view, "view"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, "No such EOL facts", back);
        }
        model.addAttribute("view", view);
        return "eol/facts";
    }

    /**
     * Resolves a name through the hierarchy: one match with a page opens it, several are listed to choose from, none
     * is a 404. {@code rank} is optional and narrows the match.
     */
    @GetMapping("/lookup")
    String lookup(@RequestParam(required = false) @Nullable EolSearchName name,
                  @RequestParam(required = false) @Nullable EolRank rank, Model model,
                  HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("lookup");
        boolean refused = methodObserver.arguments(i -> i
                .namedValue(name, "name")
                .when(narrows(rank), c -> c.namedValue(rank, "rank")))
                .observe(Level.INFO)
                .isNotValid();
        EolRank narrowing = narrows(rank) ? rank : null;
        // the form shows again what was typed, refused or not
        model.addAttribute("name", name == null ? "" : NamedValues.value(name));
        model.addAttribute("rank", narrowing == null ? "" : NamedValues.value(narrowing));
        if (refused) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            model.addAttribute("matches", List.of());
            return "eol/lookup";
        }
        List<EolNameMatch> matches = hierarchy.taxa().matching(name, narrowing).stream()
                .filter(methodObserver.validState(Level.WARN, (i, match) -> i
                        .readModel(match, "match")))
                .toList();
        if (methodObserver.state(i -> i
                .notEmpty(matches, "matchFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            model.addAttribute("matches", matches);
            return "eol/lookup";
        }
        if (matches.size() == 1 && matches.getFirst().accepted().pageId() != null) {
            return "redirect:/eol/pages/" + NamedValues.value(matches.getFirst().accepted().pageId());
        }
        model.addAttribute("matches", matches);
        return "eol/lookup";
    }

    /** The form always sends its rank field; left blank, it narrows nothing. */
    private static boolean narrows(@Nullable EolRank rank) {
        String text = rank == null ? null : NamedValues.value(rank);
        return text != null && !text.isBlank();
    }

    @GetMapping("/resources")
    String resources(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("resources");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<EolResource> resourceRows = traits.resources().all(request);
        model.addAttribute("resources", methodObserver.state(s -> s.valueObject(resourceRows, "resourcePage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(resourceRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "resource"))))
                .otherwise(() -> Pages.empty(request)));
        return "eol/resources";
    }

    @GetMapping("/resources/{resource}")
    String resource(@PathVariable EolResourceName resource, Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("resource");
        if (methodObserver.arguments(i -> i
                .entityName(resource, "resource"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "No such EOL source", "/eol/resources");
        }
        Optional<EolResource> found = traits.resources().getByName(resource);
        if (methodObserver.state(i -> i
                .isPresent(found, "resourceFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "No such EOL source", "/eol/resources");
        }
        if (methodObserver.state(i -> i
                .namedEntity(found.get(), "found"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, "No such EOL source", "/eol/resources");
        }
        model.addAttribute("resource", found.get());
        return "eol/resource";
    }

    private static int pageOrFirst(MethodObserver methodObserver, Integer page) {
        return methodObserver.arguments(i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid()
                ? 0
                : page;
    }

    /** A counted miss answers a 404 saying what was not found, with a way back. */
    private static String notFound(HttpServletResponse response, Model model, String what, String back) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("what", what);
        model.addAttribute("back", back);
        return "eol/not-found";
    }
}
