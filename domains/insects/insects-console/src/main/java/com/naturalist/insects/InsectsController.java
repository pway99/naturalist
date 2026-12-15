package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.insects.InsectEntityCollections.ImageCollection;
import com.naturalist.insects.lifestage.InsectLifeStageEntityCollections.LifeStageCollection;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.data.FileName;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.fieldnotes.render.DescriptionRenderer;
import com.naturalist.insects.render.InsectsParagraphCues;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeView;
import com.naturalist.library.GlossaryLinker;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.taxonomy.LinealRank;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.Locale;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.vision.UnreadableImageException;

@Controller
@RequestMapping("/insects")
public class InsectsController {
    private static final String CSRF_REQUEST_ATTRIBUTE = "org.springframework.security.web.csrf.CsrfToken";

    // Written by the app's NaturalistHeaderInterceptor (same literal, by convention).
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    private static java.util.Optional<NaturalistName> currentNaturalist(
            HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank()
                ? java.util.Optional.of(NaturalistName.of(s))
                : java.util.Optional.empty();
    }

    // The longest slug any insect rank name holds (InsectOrderName through InsectSpeciesName): a slug bound before its
    // rank is known is checked against it.
    private static final int INSECT_NAME_MAX_LENGTH = 64;

    // Session flag toggled by POST /insects/collection-lens; read on every insects browse request.
    private static final String COLLECTION_LENS_ATTRIBUTE = "insects.collectionLens";

    private static boolean collectionLensOn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && Boolean.TRUE.equals(session.getAttribute(COLLECTION_LENS_ATTRIBUTE));
    }

    private static String safeReturn(@Nullable String returnTo) {
        return returnTo != null && isSafeReturn(returnTo) ? returnTo : "/insects/species";
    }

    /** True when {@code returnTo} is one of this console's insect pages other than the lens endpoint itself. */
    private static boolean isSafeReturn(String returnTo) {
        return returnTo.startsWith("/insects")
                && !returnTo.startsWith("/insects/collection-lens");
    }

    private final InsectQuery insectQuery;
    private final InsectViewQuery insectViewQuery;
    private final InsectCommand insectCommand;
    private final TreeOfLifeQuery treeOfLifeQuery;
    private final DescriptionRenderer descriptionRenderer;
    private final ImageStore imageStore;
    private final GlossaryLinker glossaryLinker;

    InsectsController(InsectQuery insectQuery,
                      InsectViewQuery insectViewQuery,
                      InsectCommand insectCommand,
                      TreeOfLifeQuery treeOfLifeQuery,
                      com.naturalist.library.GlossaryTermQuery glossaryTermQuery,
                      ImageStore imageStore) {
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(insectViewQuery, "insectViewQuery");
        Objects.requireNonNull(insectCommand, "insectCommand");
        Objects.requireNonNull(treeOfLifeQuery, "treeOfLifeQuery");
        Objects.requireNonNull(glossaryTermQuery, "glossaryTermQuery");
        Objects.requireNonNull(imageStore, "imageStore");
        this.insectQuery = insectQuery;
        this.insectViewQuery = insectViewQuery;
        this.insectCommand = insectCommand;
        this.treeOfLifeQuery = treeOfLifeQuery;
        this.descriptionRenderer = new DescriptionRenderer(InsectsParagraphCues.CUES);
        this.imageStore = imageStore;
        this.glossaryLinker = GlossaryLinker.of(glossaryTermQuery
                .findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE)).content());
    }

    /**
     * Builds an {@link AncestorIntro} from a rank label plus its
     * {@link com.naturalist.fieldnotes.Description}. The {@code storageKey}
     * is keyed by rank-type (not by specific entity name) so opening one
     * Order panel keeps every Order panel open across pages — the user is
     * signalling "I want rank-context", not "I want this specific order".
     */
    private AncestorIntro intro(String label, String storageKey,
                                Description d) {
        return new AncestorIntro(label, storageKey,
                descriptionRenderer.render(d.preschool()),
                descriptionRenderer.render(d.elementary()),
                descriptionRenderer.render(d.secondary()),
                descriptionRenderer.render(d.university()));
    }

    /**
     * Class Insecta's intro, from the tree of life's description of the clade; none when the tree does not know
     * or describe Insecta.
     */
    private List<AncestorIntro> classInsectaIntros() {
        MethodObserver methodObserver = observer.forMethod("classInsectaIntros");
        Optional<CladeView> found = treeOfLifeQuery.outline(INSECTA);
        // a tree that does not know Insecta, or hands a malformed view of it, leaves the class intro off: counted
        if (methodObserver.state(s -> s
                .readModel(found.orElse(null), "insecta"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        Description description = found.get().subject().description();
        // a tree that does not describe Insecta leaves the class intro off: counted, our tree to fix
        if (methodObserver.state(s -> s
                .valueObject(description, "insectaDescription"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return List.of(intro("Class Insecta", "intro-class-open", description));
    }

    /** Class Insecta's intro, then {@code below} in order. */
    private List<AncestorIntro> withClassIntro(AncestorIntro... below) {
        List<AncestorIntro> intros = new ArrayList<>(classInsectaIntros());
        intros.addAll(List.of(below));
        return List.copyOf(intros);
    }

    /**
     * Class Insecta only — the baseline ancestor stack for listing pages
     * and the order detail page (no Linnaean rank sits above Order).
     */
    private List<AncestorIntro> classOnlyIntros() {
        return classInsectaIntros();
    }

    private List<AncestorIntro> introsForFamily(InsectOrderInfo order) {
        return withClassIntro(
                intro("Order " + NamedValues.value(order.order()), "intro-order-open", order.description()));
    }

    private List<AncestorIntro> introsForGenus(InsectOrderInfo order, InsectFamilyInfo family) {
        return withClassIntro(
                intro("Order " + NamedValues.value(order.order()), "intro-order-open", order.description()),
                intro("Family " + NamedValues.value(family.family()), "intro-family-open", family.description()));
    }

    private List<AncestorIntro> introsForSpecies(InsectOrderInfo order, InsectFamilyInfo family,
                                                 InsectGenusInfo genus) {
        return withClassIntro(
                intro("Order " + NamedValues.value(order.order()), "intro-order-open", order.description()),
                intro("Family " + NamedValues.value(family.family()), "intro-family-open", family.description()),
                intro("Genus " + NamedValues.value(genus.genus()), "intro-genus-open", genus.description()));
    }

    private List<AncestorIntro> introsForLifeStages(InsectOrderInfo order, InsectFamilyInfo family,
                                                    InsectGenusInfo genus, InsectSpeciesInfo species) {
        String binomial = NamedValues.value(genus.genus()) + " " + NamedValues.value(species.epithet());
        return withClassIntro(
                intro("Order " + NamedValues.value(order.order()), "intro-order-open", order.description()),
                intro("Family " + NamedValues.value(family.family()), "intro-family-open", family.description()),
                intro("Genus " + NamedValues.value(genus.genus()), "intro-genus-open", genus.description()),
                intro("Species " + binomial, "intro-species-open", species.description()));
    }

    /** Every catalogued insect sits within class Insecta: the clade the rank breadcrumbs start from. */
    private static final CladeName INSECTA = CladeName.of("insecta");

    /**
     * URL overrides for clades that own a landing page elsewhere in this
     * console. Insecta points at the catalog root (the orders listing) so its
     * breadcrumb segment is a click-back-to-the-top affordance. Every other
     * clade falls back to its in-console clade page ({@link CladeNav#pageUrl}) —
     * never the shared tree-of-life browser.
     */
    private static final Map<CladeName, String> CLADE_URL = Map.of(
            INSECTA, "/insects/orders");

    /**
     * The rank row's prefix every rank page shares: the steps of the trail to Insecta that hold a Linnaean rank, each
     * labelled with it (Kingdom Animalia → Phylum Arthropoda → Class Insecta). The unranked clades between them
     * (Bilateria, Ecdysozoa …) are the tree-of-life row's alone, so the rank row stays a Linnaean ladder.
     */
    private List<BreadcrumbSegment> cladePrefix() {
        MethodObserver methodObserver = observer.forMethod("cladePrefix");
        List<CladeStep> ancestry = treeOfLifeQuery.ancestry(INSECTA);
        // a tree that does not know Insecta leaves the rank pages without the prefix: counted, our tree to fix
        methodObserver.state(s -> s
                .notEmpty(ancestry, "insectaKnown"))
                .observe(Level.WARN);
        return rankSegments(ancestry.stream()
                // a malformed step is left out of the prefix: counted, our tree to fix
                .filter(methodObserver.validState(Level.WARN, (s, step) -> s
                        .valueObject(step, "step")))
                .filter(step -> step.rank().isPresent())
                .toList());
    }

    /**
     * The taxonomic breadcrumb for a clade page: the clade's <em>ranked</em> ancestors
     * (Kingdom Animalia → Phylum Arthropoda → Class Insecta …) and no further. A clade can
     * hold taxa placed at several ranks at once — Hemiptera carries both orders and genera —
     * so there is no single rank path to descend into; the ladder simply stops at the last
     * rank the clade unambiguously sits below.
     */
    private List<BreadcrumbSegment> cladeTaxonomicPrefix(CladeView view) {
        return rankSegments(view.ancestry().stream()
                .filter(step -> step.rank().isPresent())
                .toList());
    }

    private BreadcrumbSegment cladeSegment(CladeStep step) {
        String url = step.name() == null ? null : CLADE_URL.get(step.name());
        return BreadcrumbSegment.link(step.displayName(), url != null ? url : CladeNav.pageUrl(step),
                step.rank().map(InsectsController::rankLabel).orElse(null));
    }

    /** {@code KINGDOM} → {@code "Kingdom"}. */
    private static String rankLabel(LinealRank rank) {
        String name = rank.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    private List<BreadcrumbSegment> breadcrumbToOrder(InsectOrderInfo order) {
        ArrayList<BreadcrumbSegment> segments = new ArrayList<>(cladePrefix());
        segments.add(BreadcrumbSegment.current(NamedValues.value(order.order()), "Order"));
        return segments;
    }

    private List<BreadcrumbSegment> breadcrumbToFamily(InsectFamilyInfo family, InsectOrderInfo order) {
        ArrayList<BreadcrumbSegment> segments = new ArrayList<>(cladePrefix());
        segments.add(BreadcrumbSegment.link(NamedValues.value(order.order()),
                "/insects/orders/" + NamedValues.value(order.name()), "Order"));
        segments.add(BreadcrumbSegment.current(NamedValues.value(family.family()), "Family"));
        return segments;
    }

    private List<BreadcrumbSegment> breadcrumbToGenus(InsectGenusInfo genus,
                                                      InsectFamilyInfo family,
                                                      InsectOrderInfo order) {
        ArrayList<BreadcrumbSegment> segments = new ArrayList<>(cladePrefix());
        segments.add(BreadcrumbSegment.link(NamedValues.value(order.order()),
                "/insects/orders/" + NamedValues.value(order.name()), "Order"));
        segments.add(BreadcrumbSegment.link(NamedValues.value(family.family()),
                "/insects/families/" + NamedValues.value(family.name()), "Family"));
        segments.add(BreadcrumbSegment.current(NamedValues.value(genus.genus()), "Genus"));
        return segments;
    }

    private List<BreadcrumbSegment> breadcrumbToSpecies(InsectSpeciesInfo species,
                                                        InsectGenusInfo genus,
                                                        InsectFamilyInfo family,
                                                        InsectOrderInfo order) {
        ArrayList<BreadcrumbSegment> segments = new ArrayList<>(cladePrefix());
        segments.add(BreadcrumbSegment.link(NamedValues.value(order.order()),
                "/insects/orders/" + NamedValues.value(order.name()), "Order"));
        segments.add(BreadcrumbSegment.link(NamedValues.value(family.family()),
                "/insects/families/" + NamedValues.value(family.name()), "Family"));
        segments.add(BreadcrumbSegment.link(NamedValues.value(genus.genus()),
                "/insects/genera/" + NamedValues.value(genus.name()), "Genus"));
        segments.add(BreadcrumbSegment.current(
                NamedValues.value(genus.genus()) + " " + NamedValues.value(species.epithet()), "Species"));
        return segments;
    }

    private CladeTrail cladeTrail(List<InsectCladeAnchors.LineageEntry> lineage) {
        MethodObserver methodObserver = observer.forMethod("cladeTrail");
        // A page with no lineage, or whose anchor clade the tree of life does not know, renders with no
        // trail: counted, our catalog to fix.
        if (methodObserver.arguments(i -> i
                .notNull(lineage, "lineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        InsectCladeAnchors.Anchor anchor = InsectCladeAnchors.resolve(lineage);
        Optional<CladeView> found = treeOfLifeQuery.outline(anchor.clade());
        // a catalog entry missing its ancestry or subject would throw below: counted, no trail
        if (methodObserver.state(s -> s
                .readModel(found.orElse(null), "anchorClade"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return trailOf(found.get(), anchor.gapLabel());
    }

    /**
     * The two tree rows for {@code view}'s clade, read off the view: the field-guide clades (our clades on the trail, the
     * root first and the clade last, each with the narrower clades its hover menu offers) and the evolutionary lineage
     * ({@link CladeView#lineage}). The caller has checked {@code view}.
     */
    private static CladeTrail trailOf(CladeView view, String gapLabel) {
        List<CladeStep> steps = new ArrayList<>(view.cladeAncestry());
        steps.add(view.subject());
        return new CladeTrail(steps, view.lineage(), view.narrower(), gapLabel);
    }

    // ── Clade pages (the tree of life, kept in-console) ──────────────────

    /**
     * A clade's page in the insect catalog: its description, the insect taxa placed directly
     * at it grouped by Linnaean rank (Order / Family / Genus / Species — insects place clades
     * at every rank, unlike the supra-ordinal plant clades), and its narrower child clades.
     * The insect-side counterpart to the plants console's {@code /plants/clades/{slug}}, so the
     * tree-of-life breadcrumb navigates in-console and never strands the naturalist in the
     * shared browser. Plant clades bounce to the plants console and arachnid clades to the arachnids console; an
     * unknown slug is answered with the not-found page.
     */
    @GetMapping("/clades/{slug}")
    String cladeDetail(@PathVariable CladeName slug, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("cladeDetail");
        if (methodObserver.arguments(i -> i
                .entityName(slug, "slug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "clade", NamedValues.value(slug), "/insects/orders");
        }
        Optional<CladeView> found = treeOfLifeQuery.getByName(slug);
        if (methodObserver.state(i -> i
                .isPresent(found, "knownSlug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "clade", NamedValues.value(slug), "/insects/orders");
        }
        CladeView view = found.get();
        // a malformed view of a known clade cannot be shown: counted, answered as not found, our tree to fix
        if (methodObserver.state(i -> i
                .readModel(view, "clade"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, "clade", NamedValues.value(slug), "/insects/orders");
        }
        CladeStep clade = view.subject();
        if (clade.region() == CladeRegion.PLANT) {
            // a checked kebab-case slug, which is why plain concatenation is safe
            return "redirect:/plants/clades/" + NamedValues.value(slug);
        }
        if (clade.region() == CladeRegion.ARACHNID) {
            // a checked kebab-case slug, which is why plain concatenation is safe
            return "redirect:/arachnids/clades/" + NamedValues.value(slug);
        }
        Description description = clade.description();
        // a clade page without its description renders the rest of the page: counted, our tree to fix
        boolean described = !methodObserver.state(i -> i
                .valueObject(description, "description"))
                .observe(Level.WARN)
                .isNotValid();
        model.addAttribute("clade", clade);
        model.addAttribute("orders", ordersPlacedAt(slug));
        model.addAttribute("families", familiesPlacedAt(slug));
        model.addAttribute("genera", generaPlacedAt(slug));
        model.addAttribute("species", speciesPlacedAt(slug));
        model.addAttribute("childClades", view.children());
        model.addAttribute("breadcrumb", cladeTaxonomicPrefix(view));
        model.addAttribute("cladeTrail", trailOf(view, null));
        model.addAttribute("descriptionPreschool", described ? descriptionRenderer.render(description.preschool()) : "");
        model.addAttribute("descriptionElementary", described ? descriptionRenderer.render(description.elementary()) : "");
        model.addAttribute("descriptionSecondary", described ? descriptionRenderer.render(description.secondary()) : "");
        model.addAttribute("descriptionUniversity", described ? descriptionRenderer.render(description.university()) : "");
        return "insects/clades/detail";
    }

    private List<CladeTaxonCard> ordersPlacedAt(CladeName clade) {
        return Pages.stream(1000, insectQuery.orders()::findPage)
                .filter(o -> clade.equals(o.placedIn()))
                // a stored order failing its invariants is left out of the list and counted to fix
                .filter(observer.validState("ordersPlacedAt", Level.WARN, (i, o) -> i
                        .observable(o, "order")))
                .sorted(Comparator.comparing((InsectOrderInfo o) -> NamedValues.value(o.order())))
                .map(o -> new CladeTaxonCard("/insects/orders/" + NamedValues.value(o.name()), NamedValues.value(o.order())))
                .toList();
    }

    private List<CladeTaxonCard> familiesPlacedAt(CladeName clade) {
        return Pages.stream(1000, insectQuery.families()::findPage)
                .filter(f -> clade.equals(f.placedIn()))
                // a stored family failing its invariants is left out of the list and counted to fix
                .filter(observer.validState("familiesPlacedAt", Level.WARN, (i, f) -> i
                        .observable(f, "family")))
                .sorted(Comparator.comparing((InsectFamilyInfo f) -> NamedValues.value(f.family())))
                .map(f -> new CladeTaxonCard("/insects/families/" + NamedValues.value(f.name()), NamedValues.value(f.family())))
                .toList();
    }

    private List<CladeTaxonCard> generaPlacedAt(CladeName clade) {
        return Pages.stream(1000, insectQuery.genera()::findPage)
                .filter(g -> clade.equals(g.placedIn()))
                // a stored genus failing its invariants is left out of the list and counted to fix
                .filter(observer.validState("generaPlacedAt", Level.WARN, (i, g) -> i
                        .observable(g, "genus")))
                .sorted(Comparator.comparing((InsectGenusInfo g) -> NamedValues.value(g.genus())))
                .map(g -> new CladeTaxonCard("/insects/genera/" + NamedValues.value(g.name()), NamedValues.value(g.genus())))
                .toList();
    }

    private List<CladeTaxonCard> speciesPlacedAt(CladeName clade) {
        MethodObserver methodObserver = observer.forMethod("speciesPlacedAt");
        List<InsectSpeciesInfo> placedSpecies = Pages.stream(1000, insectQuery.species()::findPage)
                .filter(s -> clade.equals(s.placedIn()))
                // a stored species failing its invariants is left out of the list and counted to fix
                .filter(methodObserver.validState(Level.WARN, (i, s) -> i
                        .observable(s, "species")))
                .toList();
        java.util.Set<InsectGenusName> genusNameSet = placedSpecies.stream()
                .map(InsectSpeciesInfo::genusName)
                .collect(java.util.stream.Collectors.toSet());
        Map<InsectGenusName, InsectGenusInfo> genusByName = new LinkedHashMap<>();
        insectQuery.genera().findByNameSet(genusNameSet).stream()
                .forEach(genus -> genusByName.put(genus.name(), genus));
        return placedSpecies.stream()
                .map(s -> {
                    InsectGenusInfo genus = genusByName.get(s.genusName());
                    // a species whose stored genus is missing or invalid: counted to fix, shown by its epithet alone
                    String genusEpithet = methodObserver.state(i -> i
                            .observable(genus, "genus"))
                            .observe(Level.WARN)
                            .whenValid(() -> NamedValues.value(genus.genus()), () -> "");
                    return new CladeTaxonCard("/insects/" + NamedValues.value(s.name()),
                            (genusEpithet + " " + NamedValues.value(s.epithet())).trim());
                })
                .sorted(Comparator.comparing(CladeTaxonCard::name))
                .toList();
    }

    private List<InsectCladeAnchors.LineageEntry> lineageToOrder(InsectOrderInfo order) {
        return List.of(new InsectCladeAnchors.LineageEntry(
                order.placedIn(), NamedValues.value(order.order())));
    }

    private List<InsectCladeAnchors.LineageEntry> lineageToFamily(InsectFamilyInfo family, InsectOrderInfo order) {
        return List.of(
                new InsectCladeAnchors.LineageEntry(family.placedIn(), NamedValues.value(family.family())),
                new InsectCladeAnchors.LineageEntry(order.placedIn(), NamedValues.value(order.order())));
    }

    private List<InsectCladeAnchors.LineageEntry> lineageToGenus(InsectGenusInfo genus,
                                                                 InsectFamilyInfo family,
                                                                 InsectOrderInfo order) {
        return List.of(
                new InsectCladeAnchors.LineageEntry(genus.placedIn(), NamedValues.value(genus.genus())),
                new InsectCladeAnchors.LineageEntry(family.placedIn(), NamedValues.value(family.family())),
                new InsectCladeAnchors.LineageEntry(order.placedIn(), NamedValues.value(order.order())));
    }

    private List<InsectCladeAnchors.LineageEntry> lineageToSpecies(InsectSpeciesInfo species,
                                                                   InsectGenusInfo genus,
                                                                   InsectFamilyInfo family,
                                                                   InsectOrderInfo order) {
        String binomial = NamedValues.value(genus.genus()) + " " + NamedValues.value(species.epithet());
        return List.of(
                new InsectCladeAnchors.LineageEntry(species.placedIn(), binomial),
                new InsectCladeAnchors.LineageEntry(genus.placedIn(), NamedValues.value(genus.genus())),
                new InsectCladeAnchors.LineageEntry(family.placedIn(), NamedValues.value(family.family())),
                new InsectCladeAnchors.LineageEntry(order.placedIn(), NamedValues.value(order.order())));
    }

    @GetMapping
    String index() {
        return "redirect:/insects/orders";
    }

    @GetMapping("/identify")
    String identifyForm(@RequestParam(name = "limit", required = false) String limit,
                        @RequestParam(name = "error", required = false) String error,
                        HttpServletRequest request, Model model) {
        Object csrf = request.getAttribute(CSRF_REQUEST_ATTRIBUTE);
        if (csrf != null) {
            model.addAttribute("_csrf", csrf);
        }
        if (StringUtils.isNotBlank(limit)) {
            model.addAttribute("limit", limit);
        }
        if ("image".equals(error)) {
            model.addAttribute("imageError", true);
        }
        if ("area".equals(error)) {
            model.addAttribute("areaError", true);
        }
        if ("notes".equals(error)) {
            model.addAttribute("notesError", true);
        }
        return "insects/identify";
    }

    @PostMapping("/identify")
    String identify(@RequestParam("image") MultipartFile imageFile,
                    @RequestParam(name = "location", required = false) String location,
                    @RequestParam(name = "capturedAt", required = false) String capturedAt,
                    @RequestParam(name = "notes", required = false) String notes,
                    @RequestParam(name = "areaLat", required = false) String areaLat,
                    @RequestParam(name = "areaLon", required = false) String areaLon,
                    HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("identify");
        Optional<NaturalistName> me = currentNaturalist(request);
        if (methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/insects/identify";
        }
        if (notesTooLong(methodObserver, notes)) {
            return "redirect:/insects/identify?error=notes";
        }

        Instant capturedInstant = null;
        if (StringUtils.isNotBlank(capturedAt)) {
            try {
                capturedInstant = Instant.parse(capturedAt);
            } catch (DateTimeParseException unparsable) {
                // an unreadable capture time is caller input we carry on without: counted, identified with none
                methodObserver.arguments(i -> i
                        .isTrue(false, "capturedAt"))
                        .observe(Level.INFO);
            }
        }

        GridCell area = GridCell.of(areaLat, areaLon);
        if (areaOffTheLattice(methodObserver, area)) {
            // A claimed cell that is unreadable or off the lattice -- the image is not read, nothing is stored.
            return "redirect:/insects/identify?error=area";
        }

        byte[] bytes;
        try {
            bytes = imageFile.getBytes();
        } catch (IOException unreadable) {
            // the multipart body could not be read -- nothing is stored, the naturalist tries again
            methodObserver.noticeError("multipartRead", unreadable, Handling.SWALLOWED);
            return "redirect:/insects/identify?error=image";
        }
        ImageUpload upload = ImageUpload.of(bytes);
        if (methodObserver.state(i -> i
                .valueObject(upload, "upload"))
                .observe(Level.INFO)
                .isNotValid()) {
            // The upload is not a JPEG/PNG/WebP (or is oversize) -- nothing is stored.
            return identifyImageRefused(request, response, model);
        }

        try {
            imageStore.requireStorable(upload);
        } catch (InvariantViolationException unstorable) {
            // A valid JPEG/PNG/WebP the store cannot use (undecodable, or a declared pixel bomb) -- nothing is stored.
            return identifyImageRefused(request, response, model);
        }

        try {
            InsectRankName rankName = insectCommand.identification().identify(
                    upload,
                    new com.naturalist.vision.ImageMetadata(location, capturedInstant),
                    me.get(), notes, area);
            // the command promises the name it stored the identification under; without one there is no page to show,
            // so the naturalist lands on the species list, where the stored identification is listed
            if (methodObserver.state(i -> i
                    .identifier(rankName, "rankName"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return "redirect:/insects/species";
            }
            return "redirect:" + identifiedPage(rankName);
        } catch (com.naturalist.identification.IdentificationRefused refused) {
            // The rate gate, the bulkheads and the budget all live behind insectCommand.identification()
            // (InsectIdentificationCommandImpl), ahead of any vision call; a full store-write bulkhead is BUSY.
            // "RATE" is a UI-only query-param string, not a usage.LimitKind; a budget refusal's
            // detail is the exhausted LimitKind's name (DAILY / MONTHLY ...).
            return switch (refused.reason()) {
                case RATE_LIMITED -> "redirect:/insects/identify?limit=RATE";
                case BUDGET_EXHAUSTED -> "redirect:/insects/identify?limit=" + refused.detail();
                case BUSY -> "redirect:/insects/identify?limit=BUSY";
                // raised only by the shared identification pipeline, never by the insects command
                case UNPLACEABLE -> "redirect:/insects/identify";
            };
        } catch (ImageRefusedException unstorable) {
            // the store refused the photo's body (counted there), before any budget was reserved -- nothing is stored
            return identifyImageRefused(request, response, model);
        } catch (UnreadableImageException unreadable) {
            // vision could not read the photo (counted there, as readerAvailable, pixels or imageDecode); the reservation
            // stays spent and the command deleted the stored upload -- the same answer as a photo the store refuses
            return identifyImageRefused(request, response, model);
        }
    }

    /**
     * The page of the rank an identification was stored under: an identification lands at the most specific rank the
     * photo supports, often a family or an order, and each rank has its own page. A subspecies has no page of its own,
     * so it lands on the species list, where the stored identification is listed.
     */
    private static String identifiedPage(InsectRankName rankName) {
        return switch (rankName) {
            case InsectSpeciesName n -> "/insects/" + NamedValues.value(n);
            case InsectGenusName n -> "/insects/genera/" + NamedValues.value(n);
            case InsectFamilyName n -> "/insects/families/" + NamedValues.value(n);
            case InsectOrderName n -> "/insects/orders/" + NamedValues.value(n);
            case InsectSubspeciesName n -> "/insects/species";
        };
    }

    @GetMapping("/species")
    String list(@RequestParam(defaultValue = "0") Integer page,
                @RequestParam(name = "error", required = false) String error,
                HttpServletRequest request, Model model) {
        java.util.Optional<NaturalistName> viewer = currentNaturalist(request);
        boolean mine = collectionLensOn(request) && viewer.isPresent();
        // a page below the first (or none) is read as the first
        boolean pageRefused = observer.arguments("list", i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid();
        PageRequest pageRequest = PageRequest.console(pageRefused ? 0 : page);
        Page<InsectViews.SpeciesCard> cards = mine
                ? insectViewQuery.collectedBy(viewer.get(), pageRequest)
                : insectViewQuery.speciesCards(pageRequest, viewer.orElse(null));
        model.addAttribute("cards", cards);
        model.addAttribute("mine", mine);
        model.addAttribute("nameError", "name".equals(error));
        model.addAttribute("ancestorIntros", classOnlyIntros());
        model.addAttribute("breadcrumb", cladePrefix());
        model.addAttribute("cladeTrail", cladeTrail(List.of()));
        return "insects/list";
    }

    @GetMapping("/families")
    String families(@RequestParam(defaultValue = "0") Integer page, Model model) {
        // a page below the first (or none) is read as the first
        boolean pageRefused = observer.arguments("families", i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid();
        model.addAttribute("cards", insectViewQuery.familyCards(PageRequest.console(pageRefused ? 0 : page)));
        model.addAttribute("ancestorIntros", classOnlyIntros());
        model.addAttribute("breadcrumb", cladePrefix());
        model.addAttribute("cladeTrail", cladeTrail(List.of()));
        return "insects/families";
    }

    @GetMapping("/families/{name}")
    String familyDetail(@PathVariable InsectFamilyName name,
                        @RequestParam(name = "error", required = false) String error,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("familyDetail");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name, "/insects/families");
        }
        Optional<InsectViews.RankPage> rankPage = insectViewQuery.rankPage(name, currentNaturalist(request).orElse(null));
        return methodObserver.state(c -> c
                .isPresent(rankPage, "nameFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, name, "/insects/families"))
                .otherwise(() -> familyPage(name, rankPage.get(), error, response, model));
    }

    private String familyPage(InsectFamilyName name, InsectViews.RankPage rankPage, @Nullable String error,
                              HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("familyPage");
        if (entryRankRefused(methodObserver, rankPage, Insect::family, "family")) {
            // the catalog holds it, but its own rank is invalid: counted to fix, answered as not found
            return notFound(response, model, name, "/insects/families");
        }
        Insect insect = rankPage.insect();
        List<String> unshown = new ArrayList<>();
        InsectFamilyInfo family = insect.family().info();
        Description description = family.description();
        model.addAttribute("page", shownParts(methodObserver, rankPage, "genera", unshown));
        model.addAttribute("glossaryLinker", glossaryLinker);
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
        if (methodObserver.state(c -> c
                .readModel(insect.order(), "order")
                .whenNotNull(insect.order(), o -> o
                        .isTrue(insect.family().belongsToOrder(insect.order()), "familyBelongsToOrder")))
                .observe(Level.WARN)
                .isNotValid()) {
            unshownLineage(unshown, model);
        } else {
            InsectOrderInfo order = insect.order().info();
            model.addAttribute("breadcrumb", breadcrumbToFamily(family, order));
            model.addAttribute("cladeTrail", cladeTrail(lineageToFamily(family, order)));
            model.addAttribute("ancestorIntros", introsForFamily(order));
        }
        model.addAttribute("unshownParts", unshown);
        if ("notes".equals(error)) {
            model.addAttribute("notesError", true);
        }
        if ("observation".equals(error)) {
            model.addAttribute("observationError", true);
        }
        if ("notes-not-saved".equals(error)) {
            model.addAttribute("notesNotSavedError", true);
        }
        return "insects/family";
    }

    @GetMapping("/orders")
    String orders(@RequestParam(defaultValue = "0") Integer page, Model model) {
        // a page below the first (or none) is read as the first
        boolean pageRefused = observer.arguments("orders", i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid();
        model.addAttribute("cards", insectViewQuery.orderCards(PageRequest.console(pageRefused ? 0 : page)));
        model.addAttribute("ancestorIntros", classOnlyIntros());
        model.addAttribute("breadcrumb", cladePrefix());
        model.addAttribute("cladeTrail", cladeTrail(List.of()));
        return "insects/orders";
    }

    @GetMapping("/orders/{name}")
    String orderDetail(@PathVariable InsectOrderName name,
                       @RequestParam(name = "error", required = false) String error,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("orderDetail");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name, "/insects/orders");
        }
        Optional<InsectViews.RankPage> rankPage = insectViewQuery.rankPage(name, currentNaturalist(request).orElse(null));
        return methodObserver.state(c -> c
                .isPresent(rankPage, "nameFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, name, "/insects/orders"))
                .otherwise(() -> orderPage(name, rankPage.get(), error, response, model));
    }

    private String orderPage(InsectOrderName name, InsectViews.RankPage rankPage, @Nullable String error,
                             HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("orderPage");
        if (entryRankRefused(methodObserver, rankPage, Insect::order, "order")) {
            // the catalog holds it, but its own rank is invalid: counted to fix, answered as not found
            return notFound(response, model, name, "/insects/orders");
        }
        List<String> unshown = new ArrayList<>();
        InsectOrderInfo order = rankPage.insect().order().info();
        Description description = order.description();
        model.addAttribute("page", shownParts(methodObserver, rankPage, "families", unshown));
        model.addAttribute("unshownParts", unshown);
        model.addAttribute("glossaryLinker", glossaryLinker);
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
        model.addAttribute("breadcrumb", breadcrumbToOrder(order));
        model.addAttribute("cladeTrail", cladeTrail(lineageToOrder(order)));
        model.addAttribute("ancestorIntros", classOnlyIntros());
        if ("notes".equals(error)) {
            model.addAttribute("notesError", true);
        }
        if ("observation".equals(error)) {
            model.addAttribute("observationError", true);
        }
        if ("notes-not-saved".equals(error)) {
            model.addAttribute("notesNotSavedError", true);
        }
        return "insects/order";
    }

    @GetMapping("/genera")
    String genera(@RequestParam(defaultValue = "0") Integer page, Model model) {
        // a page below the first (or none) is read as the first
        boolean pageRefused = observer.arguments("genera", i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid();
        model.addAttribute("cards", insectViewQuery.genusCards(PageRequest.console(pageRefused ? 0 : page)));
        model.addAttribute("ancestorIntros", classOnlyIntros());
        model.addAttribute("breadcrumb", cladePrefix());
        model.addAttribute("cladeTrail", cladeTrail(List.of()));
        return "insects/genera";
    }

    @GetMapping("/genera/{name}")
    String genusDetail(@PathVariable InsectGenusName name,
                       @RequestParam(name = "error", required = false) String error,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("genusDetail");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name, "/insects/genera");
        }
        Optional<InsectViews.RankPage> rankPage = insectViewQuery.rankPage(name, currentNaturalist(request).orElse(null));
        return methodObserver.state(c -> c
                .isPresent(rankPage, "nameFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, name, "/insects/genera"))
                .otherwise(() -> genusPage(name, rankPage.get(), error, response, model));
    }

    private String genusPage(InsectGenusName name, InsectViews.RankPage rankPage, @Nullable String error,
                             HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("genusPage");
        if (entryRankRefused(methodObserver, rankPage, Insect::genus, "genus")) {
            // the catalog holds it, but its own rank is invalid: counted to fix, answered as not found
            return notFound(response, model, name, "/insects/genera");
        }
        Insect insect = rankPage.insect();
        List<String> unshown = new ArrayList<>();
        InsectGenusInfo genus = insect.genus().info();
        Description description = genus.description();
        model.addAttribute("page", shownParts(methodObserver, rankPage, "species", unshown));
        model.addAttribute("glossaryLinker", glossaryLinker);
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
        if (methodObserver.state(c -> c
                .readModel(insect.family(), "family")
                .readModel(insect.order(), "order")
                .whenNotNull(insect.family(), f -> f
                        .isTrue(insect.genus().belongsToFamily(insect.family()), "genusBelongsToFamily")
                        .isTrue(insect.family().belongsToOrder(insect.order()), "familyBelongsToOrder")))
                .observe(Level.WARN)
                .isNotValid()) {
            unshownLineage(unshown, model);
        } else {
            InsectFamilyInfo family = insect.family().info();
            InsectOrderInfo order = insect.order().info();
            model.addAttribute("breadcrumb", breadcrumbToGenus(genus, family, order));
            model.addAttribute("cladeTrail", cladeTrail(lineageToGenus(genus, family, order)));
            model.addAttribute("ancestorIntros", introsForGenus(order, family));
        }
        model.addAttribute("unshownParts", unshown);
        if ("notes".equals(error)) {
            model.addAttribute("notesError", true);
        }
        if ("observation".equals(error)) {
            model.addAttribute("observationError", true);
        }
        if ("notes-not-saved".equals(error)) {
            model.addAttribute("notesNotSavedError", true);
        }
        return "insects/genus";
    }

    /**
     * The catalog records in one functional guild. {@code guild} is read by its exact constant name
     * ({@code EnumConversion}); a name that is no guild arrives as {@code null}, is counted at INFO and answered with
     * the not-found page, which names what the URL asked for.
     */
    @GetMapping("/guild/{guild}")
    String guild(@PathVariable(name = "guild", required = false) @Nullable FunctionalGuild guild,
                 HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("guild");
        if (methodObserver.arguments(i -> i
                .notNull(guild, "guild"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "guild", lastPathSegment(request), "/insects/orders");
        }
        List<InsectFunctionalRole> roles = insectQuery.functionalRoles().getByGuild(guild).sortedByParentName().stream()
                // a stored role failing its invariants is left out of the list and counted to fix
                .filter(methodObserver.validState(Level.WARN, (i, role) -> i
                        .observable(role, "role")))
                .toList();
        model.addAttribute("selectedGuild", guild);
        model.addAttribute("guilds", FunctionalGuild.values());
        model.addAttribute("roles", roles);
        model.addAttribute("ancestorIntros", classOnlyIntros());
        model.addAttribute("breadcrumb", cladePrefix());
        model.addAttribute("cladeTrail", cladeTrail(List.of()));
        return "insects/guild";
    }

    @GetMapping("/{name}")
    String detail(@PathVariable InsectSpeciesName name,
                  @RequestParam(name = "error", required = false) String error,
                  HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("detail");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name, "/insects/species");
        }
        Optional<NaturalistName> viewer = currentNaturalist(request);
        Optional<InsectViews.RankPage> rankPage = insectViewQuery.rankPage(name, viewer.orElse(null));
        return methodObserver.state(c -> c
                .isPresent(rankPage, "nameFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, name, "/insects/species"))
                .otherwise(() -> speciesPage(name, rankPage.get(), viewer, error, request, response,
                        model));
    }

    private String speciesPage(InsectSpeciesName name, InsectViews.RankPage rankPage, Optional<NaturalistName> viewer,
                               @Nullable String error, HttpServletRequest request, HttpServletResponse response,
                               Model model) {
        MethodObserver methodObserver = observer.forMethod("speciesPage");
        if (entryRankRefused(methodObserver, rankPage, Insect::species, "species")) {
            // the catalog holds it, but its own rank is invalid: counted to fix, answered as not found
            return notFound(response, model, name, "/insects/species");
        }
        Insect i = rankPage.insect();
        List<String> unshown = new ArrayList<>();
        InsectSpeciesInfo s = i.species().info();
        Description description = s.description();
        if ("image".equals(error)) {
            model.addAttribute("imageError", true);
        }
        if ("area".equals(error)) {
            model.addAttribute("areaError", true);
        }
        if ("notes".equals(error)) {
            model.addAttribute("notesError", true);
        }
        if ("observation".equals(error)) {
            model.addAttribute("observationError", true);
        }
        if ("notes-not-saved".equals(error)) {
            model.addAttribute("notesNotSavedError", true);
        }
        if ("busy".equals(error)) {
            model.addAttribute("busyError", true);
        }
        model.addAttribute("page", shownParts(methodObserver, rankPage, "species", unshown));
        model.addAttribute("lens", collectionLensOn(request) && viewer.isPresent());
        model.addAttribute("glossaryLinker", glossaryLinker);
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
        if (methodObserver.state(c -> c
                .readModel(i.genus(), "genus")
                .readModel(i.family(), "family")
                .readModel(i.order(), "order")
                .whenNotNull(i.genus(), g -> g
                        .isTrue(i.species().belongsToGenus(i.genus()), "speciesBelongsToGenus")
                        .isTrue(i.genus().belongsToFamily(i.family()), "genusBelongsToFamily"))
                .whenNotNull(i.family(), f -> f
                        .isTrue(i.family().belongsToOrder(i.order()), "familyBelongsToOrder")))
                .observe(Level.WARN)
                .isNotValid()) {
            unshownLineage(unshown, model);
        } else {
            InsectGenusInfo genus = i.genus().info();
            InsectFamilyInfo family = i.family().info();
            InsectOrderInfo order = i.order().info();
            model.addAttribute("breadcrumb", breadcrumbToSpecies(s, genus, family, order));
            model.addAttribute("cladeTrail", cladeTrail(lineageToSpecies(s, genus, family, order)));
            model.addAttribute("ancestorIntros", introsForSpecies(order, family, genus));
        }
        model.addAttribute("unshownParts", unshown);
        return "insects/detail";
    }

    /**
     * Whether a rank page cannot be shown at all: its entry rank, the record the URL names, is missing or fails its
     * own rules. Counted at WARN, since the catalog found the name; the caller answers not found. Every other part of
     * the page is checked on its own by {@link #shownParts} and the page's lineage check (M14, part by part).
     */
    private static <R extends ReadModel> boolean entryRankRefused(MethodObserver methodObserver,
                                                                  InsectViews.RankPage rankPage,
                                                                  Function<Insect, R> rank, String rankLabel) {
        return methodObserver.arguments(c -> c
                .notNull(rankPage, "rankPage")
                .whenNotNull(rankPage, p -> p
                        .notNull(rankPage.insect(), "insect")
                        .whenNotNull(rankPage.insect(), r -> r
                                .readModel(rankPage.insect(), rank, rankLabel))))
                .observe(Level.WARN)
                .isNotValid();
    }

    /**
     * The rank page as it can be shown. Each part is checked on its own, at WARN; a part that fails its own rules is
     * replaced with its empty form and its label added to {@code unshown}, so one bad part never costs the rest of
     * the page. A viewer that fails is shown as not answered, as when the collection could not be read. A rule of
     * {@code Insect.invariants()} that spans parts is checked with the part it would leave out: the lineage rules by
     * each page's lineage check, and {@code protectedStagesMatchStageRoles} with the life stages (Pat, 2026-12-04).
     */
    private static InsectViews.RankPage shownParts(MethodObserver methodObserver, InsectViews.RankPage rankPage,
                                                   String childrenLabel, List<String> unshown) {
        Insect read = rankPage.insect();
        Insect shown = read;
        if (methodObserver.state(c -> c
                .behavioralCollection(read.observations(), "observations"))
                .observe(Level.WARN)
                .isNotValid()) {
            shown = shown.withObservations(ImageCollection.empty());
            unshown.add("photos");
        }
        if (methodObserver.state(c -> c
                .behavioralCollection(read.lifeStages(), "lifeStages")
                .isTrue(read, Insect::protectedStagesMatchStageRoles, "protectedStagesMatchStageRoles"))
                .observe(Level.WARN)
                .isNotValid()) {
            shown = shown.withLifeStages(LifeStageCollection.empty());
            unshown.add("life stages");
        }
        if (methodObserver.state(c -> c
                .readModelOrNull(read.citations(), "citations"))
                .observe(Level.WARN)
                .isNotValid()) {
            shown = shown.withCitations(null);
            unshown.add("citations");
        }
        if (methodObserver.state(c -> c
                .readModelOrNull(read.features(), "features"))
                .observe(Level.WARN)
                .isNotValid()) {
            shown = shown.withFeatures(null);
            unshown.add("features");
        }
        if (methodObserver.state(c -> c
                .namedEntityOrNull(read.role(), "role"))
                .observe(Level.WARN)
                .isNotValid()) {
            shown = shown.withRole(null);
            unshown.add("functional role");
        }
        if (methodObserver.state(c -> c
                .observableCollection(read.children(), "children"))
                .observe(Level.WARN)
                .isNotValid()) {
            shown = shown.withChildren(List.of());
            unshown.add(childrenLabel);
        }
        InsectViews.Viewer viewer = methodObserver.state(c -> c
                .valueObject(rankPage.viewer(), "viewer"))
                .observe(Level.WARN)
                .isNotValid() ? InsectViews.Viewer.unanswered() : rankPage.viewer();
        return new InsectViews.RankPage(shown, viewer);
    }

    /** The page's lineage failed its own rules: it is named as unshown, and the page is placed only within Insecta. */
    private void unshownLineage(List<String> unshown, Model model) {
        unshown.add("lineage");
        model.addAttribute("breadcrumb", cladePrefix());
        model.addAttribute("cladeTrail", cladeTrail(List.of()));
        model.addAttribute("ancestorIntros", classOnlyIntros());
    }

    @PostMapping("/collection-lens")
    String collectionLens(@RequestParam(name = "on", required = false) Boolean on,
                          @RequestParam(name = "return", required = false) String returnTo,
                          HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("collectionLens");
        // a return target off this console's insect pages is refused: the caller lands on the species list
        methodObserver.arguments(i -> i
                .isTrue(returnTo, InsectsController::isSafeReturn, "returnTo"))
                .observe(Level.INFO);
        String destination = "redirect:" + safeReturn(returnTo);
        if (methodObserver.arguments(i -> i
                .notNull(on, "on"))
                .observe(Level.INFO)
                .isNotValid()) {
            // no switch position: the lens is left as it was
            return destination;
        }
        Optional<NaturalistName> me = currentNaturalist(request);
        if (methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO)
                .isNotValid()) {
            // the lens is a signed-in naturalist's view: nothing to switch
            return destination;
        }
        request.getSession(true).setAttribute(COLLECTION_LENS_ATTRIBUTE, on);
        return destination;
    }

    @PostMapping("/{name}/observe")
    String observe(@PathVariable InsectSpeciesName name,
                   @RequestParam(name = "notes", required = false) String notes,
                   HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("observe");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/insects/species?error=name";
        }
        Optional<NaturalistName> me = currentNaturalist(request);
        if (methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/insects/" + name;
        }
        if (notesTooLong(methodObserver, notes)) {
            return "redirect:/insects/" + name + "?error=notes";
        }
        try {
            insectCommand.sightings().record(name, me.get(), notes);
        } catch (UnknownSubjectException unknown) {
            // no such insect in the catalog (counted by the command) -- nothing is recorded
            return notFound(response, model, name, "/insects/species");
        }
        return "redirect:/insects/" + name;
    }

    @PostMapping("/{name}/images")
    String addImage(@PathVariable InsectSpeciesName name,
                    @RequestParam("image") MultipartFile imageFile,
                    @RequestParam(name = "location", required = false) String location,
                    @RequestParam(name = "notes", required = false) String notes,
                    @RequestParam(name = "areaLat", required = false) String areaLat,
                    @RequestParam(name = "areaLon", required = false) String areaLon,
                    HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("addImage");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/insects/species?error=name";
        }
        if (notesTooLong(methodObserver, notes)) {
            return "redirect:/insects/" + name + "?error=notes";
        }
        Optional<NaturalistName> me = currentNaturalist(request);
        GridCell area = GridCell.of(areaLat, areaLon);
        if (areaOffTheLattice(methodObserver, area)) {
            // A claimed cell that is unreadable or off the lattice -- the image is not read, nothing is stored.
            return "redirect:/insects/" + name + "?error=area";
        }
        byte[] bytes;
        try {
            bytes = imageFile.getBytes();
        } catch (IOException unreadable) {
            // the multipart body could not be read -- nothing is stored, the naturalist tries again
            methodObserver.noticeError("multipartRead", unreadable, Handling.SWALLOWED);
            return "redirect:/insects/" + name + "?error=image";
        }
        ImageUpload upload = ImageUpload.of(bytes);
        if (methodObserver.state(i -> i
                .valueObject(upload, "upload"))
                .observe(Level.INFO)
                .isNotValid()) {
            // The upload is not a JPEG/PNG/WebP (or is oversize) -- nothing is stored.
            return addImageRefused(name, response, model);
        }

        try {
            imageStore.requireStorable(upload);
        } catch (InvariantViolationException unstorable) {
            // A valid JPEG/PNG/WebP the store cannot use (undecodable, or a declared pixel bomb) -- nothing is stored.
            return addImageRefused(name, response, model);
        }
        try {
            insectCommand.photos().add(name, upload, me.orElse(null), notes, location, area);
        } catch (UnknownSubjectException unknown) {
            // no such insect in the catalog (counted by the command) -- nothing is stored
            return notFound(response, model, name, "/insects/species");
        } catch (ImageRefusedException unstorable) {
            // the store refused the photo's body (counted there) -- nothing is stored
            return addImageRefused(name, response, model);
        } catch (BulkheadFullException busy) {
            // the store's write cap is full -- a refusal like identify's notBusy: nothing is stored, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return "redirect:/insects/" + name + "?error=busy";
        }
        return "redirect:/insects/" + name;
    }

    /**
     * Answers an image the identify edge refused (not a JPEG/PNG/WebP, oversize, a header or body that does not decode,
     * or a photo vision cannot read) with the identify form and {@code 422}, not a redirect, so the request metric's
     * {@code uri} and {@code status} show which edge a bad image came through (J2, Pat 2026-12-10).
     */
    private String identifyImageRefused(HttpServletRequest request, HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        return identifyForm(null, "image", request, model);
    }

    /**
     * Answers an image the add-photo edge refused with a small page and {@code 422}, not a redirect, for the same reason
     * as {@link #identifyImageRefused}. It tells the naturalist the photo was not added and links back to the insect.
     * It is not the species page: a body the store refuses is found inside the command, after it read the species, and
     * re-rendering the page would read it again (Pat, 2026-12-10).
     */
    private static String addImageRefused(InsectSpeciesName name, HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        model.addAttribute("name", NamedValues.value(name));
        return "insects/photo-refused";
    }

    /**
     * Stops a request whose notes the observation would refuse before it reaches the command: observes
     * the refusal through the endpoint's {@code methodObserver} and answers true, so the caller
     * redirects with {@code ?error=notes}.
     */
    private static boolean notesTooLong(MethodObserver methodObserver, @Nullable String notes) {
        return !methodObserver.arguments(i -> i
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .observe(Level.INFO)
                .violations().isEmpty();
    }

    /**
     * Answers a request for a name the catalog does not hold with the not-found page and a 404, linking back to
     * the list {@code back}. The caller has already observed why (invalid slug or unknown name).
     */
    private static String notFound(HttpServletResponse response, Model model, EntityName name, String back) {
        return notFound(response, model, NamedValues.value(name), back);
    }

    /** {@link #notFound(HttpServletResponse, Model, EntityName, String)} for a slug that is not a named value. */
    private static String notFound(HttpServletResponse response, Model model, String name, String back) {
        return notFound(response, model, "insect", name, back);
    }

    /**
     * The last segment of the request's path, as the URL spelled it: what a not-found page names when the path
     * variable did not convert ({@code null}) and so cannot say what was asked for.
     */
    private static String lastPathSegment(HttpServletRequest request) {
        return StringUtils.substringAfterLast(request.getRequestURI(), "/");
    }

    /**
     * The not-found page for a {@code kind} of thing other than an insect ({@code "guild"}, {@code "clade"}): it
     * reads "No {@code kind} named {@code name} is in the catalog."
     */
    private static String notFound(HttpServletResponse response, Model model, String kind, String name, String back) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("kind", kind);
        model.addAttribute("name", name);
        model.addAttribute("back", back);
        return "insects/not-found";
    }

    /**
     * Stops a request whose claimed {@code area} is unreadable or off the lattice before the image is
     * read: observes the refusal through the endpoint's {@code methodObserver} and answers true, so the
     * caller redirects with {@code ?error=area}. No claimed cell ({@code null}) is not a refusal.
     */
    private static boolean areaOffTheLattice(MethodObserver methodObserver, @Nullable GridCell area) {
        return !methodObserver.state(i -> i
                .valueObjectOrNull(area, "area"))
                .observe(Level.INFO)
                .violations().isEmpty();
    }

    /**
     * Saves a sighting's notes. The order, family, genus and species pages all post here, so {@code name} is the slug
     * of whichever page the form is on, and no rank is carried in the path to choose an {@link InsectRankName} permit
     * by. It is bound as the slug and checked as one (kebab case, at most an insect name's length); the handler
     * resolves it to the rank that holds it ({@link #pageHolding}), or climbs to its parent ({@link #parentPage}),
     * and answers with that rank's page. A slug no rank up to the order holds saves nothing and is answered with the
     * not-found page.
     */
    @PostMapping("/{name}/notes")
    String updateNotes(@PathVariable String name,
                       @RequestParam(name = "observationId", required = false) @Nullable InsectObservationId observationId,
                       @RequestParam("notes") String notes,
                       @RequestParam(value = "returnPath", required = false) String returnPath,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("updateNotes");
        // a malformed name is never put in a URL: the fallback is the species list instead of its page
        boolean nameRefused = methodObserver.arguments(i -> i
                .kebabFormat(name, "name")
                .maxLength(name, INSECT_NAME_MAX_LENGTH, "name"))
                .observe(Level.INFO)
                .isNotValid();
        String fallback = nameRefused ? "/insects/species" : "/insects/" + name;
        // a return path off this console's insect pages is refused: the caller lands on the fallback
        methodObserver.arguments(i -> i
                .isTrue(returnPath, InsectsController::isSafeReturnPath, "returnPath"))
                .observe(Level.INFO);
        String destination = safeReturnPath(returnPath, fallback);
        if (notesTooLong(methodObserver, notes)) {
            return "redirect:" + destination + (destination.contains("?") ? "&" : "?") + "error=notes";
        }
        if (methodObserver.arguments(i -> i
                .entityId(observationId, "observationId"))
                .observe(Level.INFO)
                .isNotValid()) {
            // a missing, malformed or non-v7 observationId (Spring hands an unreadable one on as null). It names no
            // observation, so saying so leaks nothing about who owns one (a non-owner's edit is answered "not saved" below).
            return "redirect:" + destination + (destination.contains("?") ? "&" : "?") + "error=observation";
        }
        // The sighting port owns the ownership rule: a missing id or a non-owner changes nothing
        // and both get the same "not saved" answer (no 403, so nothing leaks about who owns what).
        Optional<NaturalistName> me = currentNaturalist(request);
        if (methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO)
                .isNotValid()) {
            // only a signed-in naturalist edits notes: nothing changes, the answer looks the same
            return "redirect:" + destination;
        }
        if (nameRefused) {
            // a malformed slug names no rank (counted above): nothing is saved
            return notFound(response, model, name, "/insects/species");
        }
        Optional<String> asGiven = pageHolding(name);
        String landing;
        if (methodObserver.state(i -> i
                .isPresent(asGiven, "nameFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            // no rank holds the slug: the note climbs to the parent, a species binomial's genus
            Optional<String> parent = parentPage(name);
            if (methodObserver.state(i -> i
                    .isPresent(parent, "rankFound"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                // nothing up to the order holds it: no note is saved
                return notFound(response, model, name, "/insects/species");
            }
            // the return path names the page of a slug the catalog does not hold
            landing = parent.get();
        } else {
            landing = safeReturnPath(returnPath, asGiven.get());
        }
        try {
            insectCommand.sightings().updateNotes(observationId, me.get(), notes);
        } catch (NotesNotSavedException notSaved) {
            // a missing id or another naturalist's observation (each counted by the command): one answer for both
            return "redirect:" + landing + (landing.contains("?") ? "&" : "?") + "error=notes-not-saved";
        }
        return "redirect:" + landing;
    }

    /**
     * The page of the rank whose record holds {@code slug}, or empty when none does. Insect slugs follow Linnaean
     * nomenclature: only a species is a binomial ({@code battus-philenor}); a genus, family or order is one word. So a
     * slug with a hyphen is looked up as a species alone, and one without as a genus, a family, then an order: one
     * lookup per rank at most. The caller has checked {@code slug}.
     */
    private Optional<String> pageHolding(String slug) {
        if (slug.contains("-")) {
            return insectQuery.species().getByName(InsectSpeciesName.of(slug)).isPresent()
                    ? Optional.of("/insects/" + slug)
                    : Optional.empty();
        }
        if (insectQuery.genera().getByName(InsectGenusName.of(slug)).isPresent()) {
            return Optional.of("/insects/genera/" + slug);
        }
        if (insectQuery.families().getByName(InsectFamilyName.of(slug)).isPresent()) {
            return Optional.of("/insects/families/" + slug);
        }
        if (insectQuery.orders().getByName(InsectOrderName.of(slug)).isPresent()) {
            return Optional.of("/insects/orders/" + slug);
        }
        return Optional.empty();
    }

    /**
     * The page a note climbs to when no rank holds {@code slug}: a species binomial's genus, its first token
     * ({@code battus} from {@code battus-philenor}), when the catalog holds that genus. A one-word slug has no parent
     * to read from its spelling, and a genus the catalog does not hold names no family, so either is empty. The
     * caller has checked {@code slug}.
     */
    private Optional<String> parentPage(String slug) {
        if (!slug.contains("-")) {
            return Optional.empty();
        }
        String genus = StringUtils.substringBefore(slug, "-");
        return insectQuery.genera().getByName(InsectGenusName.of(genus)).isPresent()
                ? Optional.of("/insects/genera/" + genus)
                : Optional.empty();
    }

    /**
     * Constrains a caller-supplied redirect target to this console's own insect
     * pages. A form field is untrusted input; without the prefix check it is an
     * open redirect.
     */
    private static String safeReturnPath(@Nullable String candidate, String fallback) {
        return StringUtils.isNotBlank(candidate) && isSafeReturnPath(candidate) ? candidate : fallback;
    }

    /**
     * True when {@code candidate} is blank (no return path asked for) or one of this console's insect pages.
     */
    private static boolean isSafeReturnPath(String candidate) {
        if (StringUtils.isBlank(candidate)) {
            return true;
        }
        if (!candidate.startsWith("/insects/") || candidate.contains("//")) {
            return false;
        }
        // Defence in depth: Tomcat rejects raw control characters (e.g. CR/LF) in
        // header values at the container layer, but this validator shouldn't rely
        // on behaviour it doesn't own.
        for (int i = 0; i < candidate.length(); i++) {
            if (candidate.charAt(i) < 0x20) {
                return false;
            }
        }
        return true;
    }

    @GetMapping("/{name}/life-stages")
    String lifeStages(@PathVariable InsectSpeciesName name, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("lifeStages");
        if (methodObserver.arguments(c -> c
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name, "/insects/species");
        }
        Optional<Insect> insect = insectQuery.getByName(name);
        return methodObserver.state(c -> c
                .isPresent(insect, "nameFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, name, "/insects/species"))
                .otherwise(() -> lifeStagesPage(name, insect.get(), response, model));
    }

    private String lifeStagesPage(InsectSpeciesName name, Insect i, HttpServletResponse response, Model model) {
        if (observer.arguments("lifeStagesPage", c -> c
                .readModel(i, "insect")
                .isTrue(i, Insect::hasSpecies, "hasSpecies"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the read model is invalid: counted to fix, answered as not found
            return notFound(response, model, name, "/insects/species");
        }
        // Insect.invariants() requires the genus, family and order whenever the species is present
        InsectSpeciesInfo s = i.species().info();
        InsectGenusInfo genus = i.genus().info();
        InsectFamilyInfo family = i.family().info();
        InsectOrderInfo order = i.order().info();
        model.addAttribute("species", s);
        model.addAttribute("genus", genus);
        model.addAttribute("family", family);
        model.addAttribute("order", order);
        model.addAttribute("stages", i.lifeStages().stream().toList());
        model.addAttribute("ancestorIntros", introsForLifeStages(order, family, genus, s));
        model.addAttribute("breadcrumb", breadcrumbToSpecies(s, genus, family, order));
        model.addAttribute("cladeTrail", cladeTrail(lineageToSpecies(s, genus, family, order)));
        return "insects/life-stages";
    }

    /**
     * Streams a stored photo from the store to the client, never buffering it whole (PL-16), under
     * the media type the store sniffs. Names are unique, so the response is cacheable forever. When the store's read cap is full
     * ({@link BulkheadFullException}) the answer is an uncached 503 with {@code Retry-After},
     * so the browser retries the one photo rather than the page failing (PL-16).
     */
    @GetMapping("/images/{filename:.+}")
    ResponseEntity<Resource> image(@PathVariable FileName filename) {
        return serve("insects", filename, ImageVariant.PHOTO);
    }

    /**
     * Streams one variant of a stored photo. A missing variant is an uncached 404: a tile never
     * falls back to the full photo, and the 404 must not be remembered once the tile is written.
     */
    private ResponseEntity<Resource> serve(String space, FileName filename, ImageVariant variant) {
        MethodObserver methodObserver = observer.forMethod("serve");
        // A name with a directory part names no stored photo: answered here, before the store refuses it.
        if (!methodObserver.arguments(i -> i
                .namedValue(filename, "filename"))
                .observe(Level.INFO)
                .violations().isEmpty()) {
            return notFound();
        }
        Optional<StoredImage> found;
        try {
            found = imageStore.read(space, filename, variant);
        } catch (BulkheadFullException busy) {
            // the store's read cap is full: the browser retries this one photo
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "1")
                    .cacheControl(CacheControl.noStore())
                    .build();
        }
        // a broken link of ours, or someone probing names: the caller is told, and the miss is counted
        if (!methodObserver.state(i -> i
                .isTrue(found.isPresent(), "found"))
                .observe(Level.INFO)
                .violations().isEmpty()) {
            return notFound();
        }
        StoredImage stored = found.orElseThrow();
        // the store sniffed the media type and hands back the bytes; a blank or unparsable type, or no content, is ours to fix
        if (methodObserver.state(i -> i
                .valueObject(stored, "stored"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound();
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(stored.mediaType());
        } catch (InvalidMediaTypeException unparsable) {
            methodObserver.noticeError("mediaTypeParse", unparsable, Handling.SWALLOWED);
            return notFound();
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(stored.size())
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable())
                .body(new InputStreamResource(() -> {
                    try {
                        return stored.content().open();
                    } catch (IOException unopened) {
                        // the photo went between the lookup and the stream: counted before Spring answers 500
                        methodObserver.noticeError("streamOpen", unopened, Handling.RETHROWN);
                        throw unopened;
                    }
                }));
    }

    /** An uncached 404: the photo may be written later, so the miss must not be remembered. */
    private static ResponseEntity<Resource> notFound() {
        return ResponseEntity.notFound()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * Streams the stored tile of a photo, the scaled-down copy the galleries show. A photo stored
     * before tiles existed has none until it is conformed, and that is a 404, never the full photo.
     */
    @GetMapping("/images/tile/{filename:.+}")
    ResponseEntity<Resource> tile(@PathVariable FileName filename) {
        return serve("insects", filename, ImageVariant.TILE);
    }

    private static final Observer observer = Observer.forClass(InsectsController.class);
    /** The clades each organism console catalogues, and the catalogue a rank row's menu crosses to for each. */
    private static final Map<CladeName, String> CATALOGUES = Map.of(INSECTA, "/insects/orders", CladeName.of("arachnida"), "/arachnids/orders", CladeName.of("plantae"), "/plants/orders");

    /**
     * The ranked steps as rank-row segments, each with a menu across to the catalogues of the other groups at its rank
     * (Kingdom Animalia → Plantae, Class Insecta → Arachnida), so the naturalist can browse from one catalogue to
     * another.
     */
    private List<BreadcrumbSegment> rankSegments(List<CladeStep> ranked) {
        TreeOfLifeQuery.CladeTreeNode tree = treeOfLifeQuery.tree();
        // a malformed tree offers no way across to the other catalogues: counted, our tree to fix; the row renders on
        if (observer.state("rankSegments", s -> s
                .readModel(tree, "tree"))
                .observe(Level.WARN)
                .isNotValid()) {
            return ranked.stream().map(this::cladeSegment).toList();
        }
        return ranked.stream()
                .map(step -> step.name() == null
                        ? cladeSegment(step)
                        : cladeSegment(step).withPeers(peersOf(tree, step.name())))
                .toList();
    }

    /** The menu for the rank segment of {@code name}: one link per catalogue in a group of its rank, "Animalia › Insecta" when the catalogue lies below that group. */
    private static List<BreadcrumbSegment> peersOf(TreeOfLifeQuery.CladeTreeNode tree, CladeName name) {
        return tree.peerRoutes(name, CATALOGUES.keySet()).stream()
                .map(route -> BreadcrumbSegment.link(route.size() == 1
                                ? route.getFirst().displayName()
                                : route.getFirst().displayName() + " › " + route.getLast().displayName(),
                        CATALOGUES.get(route.getLast().name()), null))
                .toList();
    }

}
