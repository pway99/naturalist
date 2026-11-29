package com.naturalist.chemistry;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.chemistry.compound.Compound;
import com.naturalist.chemistry.compound.CompoundDepiction;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.compound.CompoundQuery;
import com.naturalist.chemistry.catalog.BackReferencesViewModel;
import com.naturalist.chemistry.element.Element;
import com.naturalist.chemistry.element.ElementName;
import com.naturalist.chemistry.element.ElementQuery;
import com.naturalist.chemistry.product.Product;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.chemistry.product.ProductQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.EntityNameSet;
import com.naturalist.ddd.Named;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/chemistry")
public class ChemistryController {

    private static final Observer observer = Observer.forClass(ChemistryController.class);

    private final CompoundQuery compoundQuery;
    private final ProductQuery productQuery;
    private final ElementQuery elementQuery;
    private final DepictionRenderer depictionRenderer;
    private final Catalog catalog;
    private final EntityRefLinker linker;

    ChemistryController(DepictionRenderer depictionRenderer,
                        Catalog catalog,
                        EntityRefLinker linker,
                        CompoundQuery compoundQuery,
                        ProductQuery productQuery,
                        ElementQuery elementQuery) {
        Objects.requireNonNull(depictionRenderer, "depictionRenderer");
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(linker, "linker");
        Objects.requireNonNull(compoundQuery, "compoundQuery");
        Objects.requireNonNull(productQuery, "productQuery");
        Objects.requireNonNull(elementQuery, "elementQuery");
        this.depictionRenderer = depictionRenderer;
        this.catalog = catalog;
        this.linker = linker;
        this.compoundQuery = compoundQuery;
        this.productQuery = productQuery;
        this.elementQuery = elementQuery;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("list");
        PageRequest request = pageRequest(methodObserver, page);
        Page<Compound> compoundsPage = validRows(methodObserver, request,
                compoundQuery.compounds().findPage(request), "compound");
        // a missing set is counted and read as no depictions; a stored name that fails is counted and left out
        EntityNameSet<CompoundName> depicted = compoundQuery.depictions().allDepictedCompounds();
        Set<String> depictableSlugs = methodObserver.state(s -> s
                .notNull(depicted, "depictedCompounds"))
                .observe(Level.WARN)
                .isNotValid()
                ? Set.of()
                : depicted.stream()
                .filter(n -> !methodObserver.state(s -> s
                        .entityName(n, "depictedCompound"))
                        .observe(Level.WARN)
                        .isNotValid())
                .map(CompoundName::value)
                .collect(Collectors.toSet());
        model.addAttribute("compoundsPage", compoundsPage);
        model.addAttribute("depictableSlugs", depictableSlugs);
        return "chemistry/list";
    }

    @GetMapping("/{name}")
    String detail(@PathVariable CompoundName name, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("detail");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "compound", name, "/chemistry");
        }
        Optional<Compound> compound = compoundQuery.compounds().getByName(name);
        return methodObserver.state(c -> c
                .isPresent(compound, "nameFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, "compound", name, "/chemistry"))
                .otherwise(() -> compoundPage(name, compound.get(), response, model));
    }

    private String compoundPage(CompoundName name, Compound compound, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("compoundPage");
        if (methodObserver.state(c -> c
                .namedEntity(compound, "compound"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the record is invalid: counted to fix, answered as not found
            return notFound(response, model, "compound", name, "/chemistry");
        }
        CompoundName compoundName = compound.name();
        // an invalid stored depiction is counted and shown as none, as the depiction endpoint answers it
        Optional<CompoundDepiction> depiction = compoundQuery.depictions().getByCompoundName(compoundName)
                .filter(d -> !methodObserver.state(c -> c
                        .observable(d, "depiction"))
                        .observe(Level.WARN)
                        .isNotValid());
        BackReferencesViewModel backReferences = BackReferencesViewModel.from(catalog.findReferencesTo(compoundName), linker);
        // a missing or invalid element page is counted and read as no links; a stored element that fails its
        // invariants is counted and left out of the links
        Page<Element> elements = elementQuery.findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE));
        List<Element> elementRows = methodObserver.state(c -> c
                .valueObject(elements, "elementPage"))
                .observe(Level.WARN)
                .isNotValid()
                ? List.of()
                : elements.content();
        Set<String> linkableElements = elementRows.stream()
                .filter(e -> !methodObserver.state(c -> c
                        .namedEntity(e, "element"))
                        .observe(Level.WARN)
                        .isNotValid())
                .map(e -> NamedValues.value(e.name()))
                .collect(Collectors.toSet());
        model.addAttribute("compound", compound);
        model.addAttribute("hasDepiction", depiction.isPresent());
        model.addAttribute("depictionNote", depiction.map(CompoundDepiction::note).orElse(null));
        model.addAttribute("backReferences", backReferences);
        model.addAttribute("linkableElements", linkableElements);
        return "chemistry/detail";
    }

    @GetMapping(value = "/{name}/depiction.svg", produces = "image/svg+xml")
    ResponseEntity<String> depiction(@PathVariable CompoundName name) {
        MethodObserver methodObserver = observer.forMethod("depiction");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return ResponseEntity.notFound().build();
        }
        Optional<CompoundDepiction> depiction = compoundQuery.depictions().getByCompoundName(name);
        if (methodObserver.state(c -> c
                .isPresent(depiction, "depictionFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return ResponseEntity.notFound().build();
        }
        if (methodObserver.state(c -> c
                .observable(depiction.get(), "depiction"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the record is invalid: counted to fix, answered as no depiction
            return ResponseEntity.notFound().build();
        }
        // a SMILES the renderer cannot draw is noticed there and answered as no depiction
        String svg = depictionRenderer.renderSvg(depiction.get());
        if (svg == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.valueOf("image/svg+xml"))
                .body(svg);
    }

    @GetMapping("/elements")
    String elementList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("elementList");
        PageRequest request = pageRequest(methodObserver, page);
        Page<Element> elementsPage = validRows(methodObserver, request, elementQuery.findPage(request), "element");
        model.addAttribute("elementsPage", elementsPage);
        return "chemistry/elements/list";
    }

    @GetMapping("/elements/{name}")
    String elementDetail(@PathVariable ElementName name, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("elementDetail");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "element", name, "/chemistry/elements");
        }
        Optional<Element> element = elementQuery.getByName(name);
        if (methodObserver.state(c -> c
                .isPresent(element, "nameFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "element", name, "/chemistry/elements");
        }
        if (methodObserver.state(c -> c
                .namedEntity(element.get(), "element"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the record is invalid: counted to fix, answered as not found
            return notFound(response, model, "element", name, "/chemistry/elements");
        }
        model.addAttribute("element", element.get());
        return "chemistry/elements/detail";
    }

    @GetMapping("/products")
    String productList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("productList");
        PageRequest request = pageRequest(methodObserver, page);
        Page<Product> productsPage = validRows(methodObserver, request, productQuery.findPage(request), "product");
        model.addAttribute("productsPage", productsPage);
        return "chemistry/products/list";
    }

    @GetMapping("/products/{name}")
    String productDetail(@PathVariable ProductName name, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("productDetail");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "product", name, "/chemistry/products");
        }
        Optional<Product> product = productQuery.getByName(name);
        if (methodObserver.state(c -> c
                .isPresent(product, "nameFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "product", name, "/chemistry/products");
        }
        if (methodObserver.state(c -> c
                .namedEntity(product.get(), "product"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the record is invalid: counted to fix, answered as not found
            return notFound(response, model, "product", name, "/chemistry/products");
        }
        // a stored compound that fails its invariants is counted and left out of the formulation list
        List<Compound> compounds = compoundQuery.compounds().findByNameSet(product.get().compounds()).stream()
                .filter(c -> !methodObserver.state(s -> s
                        .namedEntity(c, "compound"))
                        .observe(Level.WARN)
                        .isNotValid())
                .sorted(Comparator.comparing((Compound c) -> NamedValues.value(c.name())))
                .toList();
        model.addAttribute("product", product.get());
        model.addAttribute("compounds", compounds);
        return "chemistry/products/detail";
    }

    /** A page below the first (or none) is counted at INFO and read as the first. */
    private static PageRequest pageRequest(MethodObserver methodObserver, Integer page) {
        boolean pageRefused = methodObserver.arguments(i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid();
        return PageRequest.console(pageRefused ? 0 : page);
    }

    /**
     * The page with every stored row that fails its invariants counted at WARN and left out; the paging
     * (number, size, what lies ahead) is the read's own, so the page links stay as they were. A missing or
     * invalid page is counted and answered as an empty page at the requested position.
     */
    private static <T extends Named<?>> Page<T> validRows(MethodObserver methodObserver, PageRequest request,
                                                          Page<T> page, String kind) {
        if (methodObserver.state(s -> s
                .valueObject(page, kind + "Page"))
                .observe(Level.WARN)
                .isNotValid()) {
            return new Page<>(List.of(), request.pageNumber(), request.pageSize(), 0, false);
        }
        List<T> valid = page.content().stream()
                .filter(row -> !methodObserver.state(s -> s
                        .namedEntity(row, kind))
                        .observe(Level.WARN)
                        .isNotValid())
                .toList();
        return new Page<>(valid, page.pageNumber(), page.pageSize(), page.pagesAheadKnown(),
                page.moreBeyondLookahead());
    }

    private static String notFound(HttpServletResponse response, Model model, String kind, EntityName name,
                                   String back) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("kind", kind);
        model.addAttribute("name", NamedValues.value(name));
        model.addAttribute("back", back);
        return "chemistry/not-found";
    }
}
