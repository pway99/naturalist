package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.ImageGallery;
import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.data.FileName;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.fieldnotes.Description;
import com.naturalist.fieldnotes.render.DescriptionRenderer;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.StoredImage;
import com.naturalist.resilience.BulkheadFullException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The arachnid catalog pages: species, rank pages, the clades within Arachnida, and the photos. Each rank page
 * shows a spider as what it is — its Tree of Life row runs through Arachnida, not Insecta; it states how the
 * spider hunts where an insect page shows a guild; and it has no life-stages plate, because spiders do not
 * metamorphose.
 *
 * <p>Each page reads its rank chain once, upward from the subject. The hunting strategy comes from the
 * records the page has already read: the family's own on a family or genus page, and
 * {@link ArachnidSpecies#huntingStrategyOr}, the rule {@link ArachnidQuery#huntingStrategyOf} also applies,
 * on a species page. Asking the query would read the same species, genus and family again within one request.
 */
@Controller
@RequestMapping("/arachnids")
public class ArachnidsController {

    /** The highest journal page that cannot overflow the read's offset; a larger one is read as the first. */
    private static final int MAX_JOURNAL_PAGE = Integer.MAX_VALUE / PageRequest.DEFAULT_CONSOLE_PAGE_SIZE - 1;

    private static final Observer observer = Observer.forClass(ArachnidsController.class);

    private static final String ORDERS = "/arachnids/orders";

    /** Class Arachnida: the catalog landings' Tree of Life row ends here, and its intro heads every page. */
    private static final CladeName ARACHNIDA = CladeName.of("arachnida");

    private static final ArachnidsDomain ARACHNIDS = new ArachnidsDomain();

    // Written by the app's NaturalistHeaderInterceptor (same literal, by convention).
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    private final ArachnidQuery arachnidQuery;
    private final TreeOfLifeQuery treeOfLifeQuery;
    private final ImageStore imageStore;
    private final JournalQuery journalQuery;
    private final DescriptionRenderer descriptionRenderer;

    ArachnidsController(ArachnidQuery arachnidQuery, TreeOfLifeQuery treeOfLifeQuery, ImageStore imageStore,
                        JournalQuery journalQuery) {
        Objects.requireNonNull(arachnidQuery, "arachnidQuery");
        Objects.requireNonNull(treeOfLifeQuery, "treeOfLifeQuery");
        Objects.requireNonNull(imageStore, "imageStore");
        Objects.requireNonNull(journalQuery, "journalQuery");
        this.arachnidQuery = arachnidQuery;
        this.treeOfLifeQuery = treeOfLifeQuery;
        this.imageStore = imageStore;
        this.journalQuery = journalQuery;
        this.descriptionRenderer = new DescriptionRenderer(List.of("In the garden"));
    }

    // ── Lists ────────────────────────────────────────────────────────────

    @GetMapping
    String speciesList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("speciesList");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<ArachnidSpecies> speciesPage = Pages.validRows(methodObserver, request,
                arachnidQuery.species().findPage(request), "species");
        model.addAttribute("speciesPage", speciesPage);
        addCatalogContext(model);
        return "arachnids/list";
    }

    @GetMapping("/orders")
    String orderList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("orderList");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<ArachnidOrder> ordersPage = Pages.validRows(methodObserver, request,
                arachnidQuery.orders().findPage(request), "order");
        model.addAttribute("ordersPage", ordersPage);
        addCatalogContext(model);
        return "arachnids/orders/list";
    }

    @GetMapping("/families")
    String familyList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("familyList");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<ArachnidFamily> familiesPage = Pages.validRows(methodObserver, request,
                arachnidQuery.families().findPage(request), "family");
        model.addAttribute("familiesPage", familiesPage);
        addCatalogContext(model);
        return "arachnids/families/list";
    }

    /** The context bar of a catalog-wide list: the Arachnids root and the Tree of Life row down to Arachnida. */
    private void addCatalogContext(Model model) {
        model.addAttribute("breadcrumb", rankPrefix());
        model.addAttribute("cladeTrail", trailTo(ARACHNIDA, null));
        model.addAttribute("ancestorIntros", classIntros());
    }

    // ── Rank pages ───────────────────────────────────────────────────────

    @GetMapping("/orders/{name}")
    String orderDetail(@PathVariable("name") ArachnidOrderName orderName,
                       @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("orderDetail");
        if (methodObserver.arguments(c -> c
                .entityName(orderName, "orderName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, orderName, ORDERS);
        }
        Optional<ArachnidOrder> found = arachnidQuery.orders().getByName(orderName);
        if (methodObserver.state(c -> c
                .isPresent(found, "order"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, orderName, ORDERS);
        }
        ArachnidOrder order = found.get();
        if (methodObserver.state(c -> c
                .namedEntity(order, "storedOrder"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, orderName, ORDERS);
        }
        List<ArachnidFamily> families = arachnidQuery.families().forOrderName(orderName).stream()
                .filter(methodObserver.validState(Level.WARN, (c, family) -> c.namedEntity(family, "family")))
                .sorted(Comparator.comparing((ArachnidFamily family) -> NamedValues.value(family.name())))
                .toList();
        model.addAttribute("order", order);
        model.addAttribute("families", families);
        model.addAttribute("images", imagesOf(orderName));
        model.addAttribute("childImages", subtreeImagesOf(families.stream().map(ArachnidFamily::name)));
        model.addAttribute("breadcrumb", breadcrumb(null, null, null,
                BreadcrumbSegment.current(NamedValues.value(order.order()), "Order")));
        model.addAttribute("cladeTrail", cladeTrailFor(order));
        model.addAttribute("ancestorIntros", intros(null, null, null));
        addDescription(model, order.description());
        addYourJournal(request, orderName, journalPage, ORDERS + "/" + NamedValues.value(orderName),
                model);
        return "arachnids/orders/detail";
    }

    @GetMapping("/families/{name}")
    String familyDetail(@PathVariable("name") ArachnidFamilyName familyName,
                        @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("familyDetail");
        if (methodObserver.arguments(c -> c
                .entityName(familyName, "familyName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, familyName, "/arachnids/families");
        }
        Optional<ArachnidFamily> found = arachnidQuery.families().getByName(familyName);
        if (methodObserver.state(c -> c
                .isPresent(found, "family"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, familyName, "/arachnids/families");
        }
        ArachnidFamily family = found.get();
        if (methodObserver.state(c -> c
                .namedEntity(family, "storedFamily"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, familyName, "/arachnids/families");
        }
        ArachnidOrder order = parent(arachnidQuery.orders().getByName(family.orderName()), "order");
        List<ArachnidGenus> genera = arachnidQuery.genera().forFamilyName(familyName).stream()
                .filter(methodObserver.validState(Level.WARN, (c, genus) -> c.namedEntity(genus, "genus")))
                .sorted(Comparator.comparing((ArachnidGenus genus) -> NamedValues.value(genus.name())))
                .toList();
        model.addAttribute("family", family);
        model.addAttribute("genera", genera);
        model.addAttribute("huntingStrategy", family.huntingStrategy());
        model.addAttribute("images", imagesOf(familyName));
        model.addAttribute("childImages", subtreeImagesOf(genera.stream().map(ArachnidGenus::name)));
        model.addAttribute("breadcrumb", breadcrumb(order, null, null,
                BreadcrumbSegment.current(NamedValues.value(family.family()), "Family")));
        model.addAttribute("cladeTrail", cladeTrailFor(order));
        model.addAttribute("ancestorIntros", intros(order, null, null));
        addDescription(model, family.description());
        addYourJournal(request, familyName, journalPage,
                "/arachnids/families/" + NamedValues.value(familyName), model);
        return "arachnids/families/detail";
    }

    @GetMapping("/genera/{name}")
    String genusDetail(@PathVariable("name") ArachnidGenusName genusName,
                       @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("genusDetail");
        if (methodObserver.arguments(c -> c
                .entityName(genusName, "genusName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, genusName, ORDERS);
        }
        Optional<ArachnidGenus> found = arachnidQuery.genera().getByName(genusName);
        if (methodObserver.state(c -> c
                .isPresent(found, "genus"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, genusName, ORDERS);
        }
        ArachnidGenus genus = found.get();
        if (methodObserver.state(c -> c
                .namedEntity(genus, "storedGenus"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, genusName, ORDERS);
        }
        ArachnidFamily family = parent(arachnidQuery.families().getByName(genus.familyName()), "family");
        ArachnidOrder order = family == null ? null : parent(arachnidQuery.orders().getByName(family.orderName()), "order");
        List<ArachnidSpecies> species = arachnidQuery.species().forGenusName(genusName).stream()
                .filter(methodObserver.validState(Level.WARN, (c, one) -> c.namedEntity(one, "species")))
                .sorted(Comparator.comparing((ArachnidSpecies one) -> NamedValues.value(one.name())))
                .toList();
        model.addAttribute("genus", genus);
        model.addAttribute("species", species);
        // a genus hunts as its family does
        model.addAttribute("huntingStrategy", family == null ? null : family.huntingStrategy());
        model.addAttribute("images", imagesOf(genusName));
        model.addAttribute("childImages", subtreeImagesOf(species.stream().map(ArachnidSpecies::name)));
        model.addAttribute("breadcrumb", breadcrumb(order, family, null,
                BreadcrumbSegment.current(NamedValues.value(genus.genus()), "Genus")));
        model.addAttribute("cladeTrail", cladeTrailFor(order));
        model.addAttribute("ancestorIntros", intros(order, family, null));
        addDescription(model, genus.description());
        addYourJournal(request, genusName, journalPage, "/arachnids/genera/" + NamedValues.value(genusName),
                model);
        return "arachnids/genera/detail";
    }

    @GetMapping("/{name}")
    String speciesDetail(@PathVariable("name") ArachnidSpeciesName speciesName,
                         @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                         HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("speciesDetail");
        if (methodObserver.arguments(c -> c
                .entityName(speciesName, "speciesName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, speciesName, "/arachnids");
        }
        Optional<ArachnidSpecies> found = arachnidQuery.species().getByName(speciesName);
        if (methodObserver.state(c -> c
                .isPresent(found, "species"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, speciesName, "/arachnids");
        }
        ArachnidSpecies species = found.get();
        if (methodObserver.state(c -> c
                .namedEntity(species, "storedSpecies"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, speciesName, "/arachnids");
        }
        ArachnidGenus genus = parent(arachnidQuery.genera().getByName(species.genusName()), "genus");
        ArachnidFamily family = genus == null ? null : parent(arachnidQuery.families().getByName(genus.familyName()), "family");
        ArachnidOrder order = family == null ? null : parent(arachnidQuery.orders().getByName(family.orderName()), "order");
        model.addAttribute("species", species);
        model.addAttribute("genus", genus);
        // the species' own strategy where it states one, else its family's
        model.addAttribute("huntingStrategy", species.huntingStrategyOr(family).orElse(null));
        model.addAttribute("images", imagesOf(speciesName));
        model.addAttribute("breadcrumb", breadcrumb(order, family, genus,
                BreadcrumbSegment.current(NamedValues.value(species.epithet()), "Species")));
        model.addAttribute("cladeTrail", cladeTrailFor(order));
        model.addAttribute("ancestorIntros", intros(order, family, genus));
        addDescription(model, species.description());
        addYourJournal(request, speciesName, journalPage, "/arachnids/" + NamedValues.value(speciesName),
                model);
        return "arachnids/detail";
    }

    private static Optional<NaturalistName> currentNaturalist(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank() ? Optional.of(NaturalistName.of(s)) : Optional.empty();
    }

    /**
     * The rank page's private section, "Your journal (only you see this)", for the signed-in naturalist: one page of
     * their own sightings with exactly this rank as a participant, newest first, in one read, and the photos of them
     * tagged with it, in one more. Signed out, nothing is read and the page has no section. A stored sighting or photo
     * that fails its rules is counted at WARN and left out; a page below the first is read as the first, counted at INFO.
     */
    private void addYourJournal(HttpServletRequest request, EntityName rank, Integer journalPage, String pageUrl,
                                Model model) {
        Optional<NaturalistName> me = currentNaturalist(request);
        if (me.isEmpty()) {
            return;
        }
        MethodObserver methodObserver = observer.forMethod("addYourJournal");
        // the caller observes what it passes on, though the journal read checks it too (Pat, 2026-12-15)
        methodObserver.state(c -> c
                .entityName(me.get(), "naturalist"))
                .throwWhenInvalid();
        EntityRef subject = new EntityRef(ARACHNIDS, rank);
        PageRequest pageRequest = PageRequest.console(methodObserver.arguments(i -> i
                .atLeast(journalPage, 0, "journalPage")
                .atMost(journalPage, MAX_JOURNAL_PAGE, "journalPage"))
                .observe(Level.INFO)
                .isNotValid() ? 0 : journalPage);
        Page<Sighting> sightings = Pages.validRows(methodObserver, pageRequest,
                journalQuery.sightings().forNaturalistAndParticipant(me.get(), subject, pageRequest), "sighting");
        Set<SightingId> ids = sightings.content().stream().map(Sighting::id).collect(Collectors.toSet());
        List<SightingPhoto> photos = ids.isEmpty() ? List.of() : journalQuery.photos().forSightings(ids).stream()
                .filter(methodObserver.validState(Level.WARN, (c, photo) -> c.namedEntity(photo, "sightingPhoto")))
                .filter(photo -> photo.shows().contains(subject))
                .toList();
        model.addAttribute("yourJournal", new ArachnidJournalSection(sightings, photos, pageUrl));
    }

    /**
     * A rank's parent, or null when the record it names is missing or fails its invariants: our own data out
     * of step, counted to fix. The page still renders, with a shorter breadcrumb.
     */
    private static <E extends NamedEntity<?>> @Nullable E parent(Optional<E> found, String rank) {
        MethodObserver methodObserver = observer.forMethod("parent");
        if (methodObserver.state(c -> c
                .isPresent(found, rank))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        E parent = found.get();
        if (methodObserver.state(c -> c
                .namedEntity(parent, rank))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return parent;
    }

    private List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> imagesOf(
            ArachnidRankName rankName) {
        // a stored image that fails its invariants is counted to fix and left out; the rest still show
        return arachnidQuery.images().forParentName(rankName).stream()
                .filter(observer.validState("imagesOf", Level.WARN, (c, image) -> c.namedEntity(image, "image")))
                .toList();
    }

    /**
     * Each child card's pictures: the photos of that child's whole subtree, read in one batched call
     * across the siblings. The page's own photos stay {@link #imagesOf}, so none shows twice.
     */
    private Map<ArachnidRankName, List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>>
    subtreeImagesOf(Stream<? extends ArachnidRankName> children) {
        Set<ArachnidRankName> childNames = children.collect(Collectors.toCollection(LinkedHashSet::new));
        if (childNames.isEmpty()) {
            return Map.of();
        }
        ImageGallery gallery = arachnidQuery.images().forRankHierarchies(childNames);
        Map<ArachnidRankName, List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> byChild =
                new LinkedHashMap<>();
        for (ArachnidRankName child : childNames) {
            // a stored image that fails its invariants is counted to fix and left out; the rest still show
            byChild.put(child, gallery.forEntity(child).stream()
                    .filter(observer.validState("subtreeImagesOf", Level.WARN, (c, image) -> c.namedEntity(image, "image")))
                    .toList());
        }
        return byChild;
    }

    // ── Breadcrumb, clade trail and ancestor intros ──────────────────────

    private static BreadcrumbSegment root() {
        return BreadcrumbSegment.link("Arachnids", ORDERS, null);
    }

    /**
     * The rank ladder: the ranked prefix from the kingdom ({@link #rankPrefix}), a link per known ancestor, then the
     * subject as the current segment.
     */
    private List<BreadcrumbSegment> breadcrumb(@Nullable ArachnidOrder order, @Nullable ArachnidFamily family,
                                               @Nullable ArachnidGenus genus, BreadcrumbSegment current) {
        ArrayList<BreadcrumbSegment> segments = new ArrayList<BreadcrumbSegment>();
        segments.addAll(rankPrefix());
        if (order != null) {
            segments.add(BreadcrumbSegment.link(NamedValues.value(order.order()),
                    ORDERS + "/" + NamedValues.value(order.name()), "Order"));
        }
        if (family != null) {
            segments.add(BreadcrumbSegment.link(NamedValues.value(family.family()),
                    "/arachnids/families/" + NamedValues.value(family.name()), "Family"));
        }
        if (genus != null) {
            segments.add(BreadcrumbSegment.link(NamedValues.value(genus.genus()),
                    "/arachnids/genera/" + NamedValues.value(genus.name()), "Genus"));
        }
        segments.add(current);
        return segments;
    }

    /**
     * The Tree of Life row for a rank page: the lineage down to the order's placement. Arachnids attach the
     * clade at the order, so lower ranks resolve through it; empty when the order is unknown or unplaced.
     */
    private ArachnidCladeTrail cladeTrailFor(@Nullable ArachnidOrder order) {
        if (order == null || order.placedIn() == null) {
            return ArachnidCladeTrail.none();
        }
        return trailTo(order.placedIn(), null);
    }

    /**
     * The Tree of Life row to the clade named {@code name}, from the shared library read model: its steps root →
     * clade, each named step with the narrower clades its hover menu offers. A clade the library holds no view for
     * is our own data out of step, counted to fix; the page renders without its Tree of Life row.
     */
    private ArachnidCladeTrail trailTo(CladeName name, @Nullable CladeName current) {
        MethodObserver methodObserver = observer.forMethod("trailTo");
        Optional<CladeView> found = treeOfLifeQuery.outline(name);
        if (methodObserver.state(c -> c
                .isPresent(found, "cladeViewFound"))
                .observe(Level.WARN)
                .isNotValid()) {
            return ArachnidCladeTrail.none();
        }
        CladeView view = found.get();
        if (methodObserver.state(c -> c
                .readModel(view, "cladeView"))
                .observe(Level.WARN)
                .isNotValid()) {
            return ArachnidCladeTrail.none();
        }
        return trailOf(view, current);
    }

    /** The row to {@code view}'s clade, all read off the view. The caller has checked {@code view}. */
    private static ArachnidCladeTrail trailOf(CladeView view, @Nullable CladeName current) {
        ArrayList<CladeStep> steps = new ArrayList<CladeStep>(view.cladeAncestry());
        steps.add(view.subject());
        return new ArachnidCladeTrail(steps, view.lineage(), view.narrower(), current);
    }

    private AncestorIntro intro(String label, String storageKey, Description description) {
        return new AncestorIntro(label, storageKey,
                descriptionRenderer.render(description.preschool()),
                descriptionRenderer.render(description.elementary()),
                descriptionRenderer.render(description.secondary()),
                descriptionRenderer.render(description.university()));
    }

    /**
     * Class Arachnida's intro, the body-plan contrast with the insects, on every page: from the tree of life's
     * description of the clade; none when the tree does not know or describe Arachnida.
     */
    private List<AncestorIntro> classIntros() {
        MethodObserver methodObserver = observer.forMethod("classIntros");
        Optional<CladeView> found = treeOfLifeQuery.outline(ARACHNIDA);
        // a tree that does not know Arachnida, or hands a malformed view of it, leaves the class intro off: counted
        if (methodObserver.state(s -> s
                .readModel(found.orElse(null), "arachnida"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        Description description = found.get().subject().description();
        // a tree that does not describe Arachnida leaves the class intro off: counted, our tree to fix
        if (methodObserver.state(s -> s
                .valueObject(description, "arachnidaDescription"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return List.of(intro("Class Arachnida", "intro-class-open", description));
    }

    /** Class Arachnida, then each known ancestor rank of the subject, broadest first. */
    private List<AncestorIntro> intros(@Nullable ArachnidOrder order, @Nullable ArachnidFamily family,
                                       @Nullable ArachnidGenus genus) {
        ArrayList<AncestorIntro> intros = new ArrayList<AncestorIntro>();
        intros.addAll(classIntros());
        if (order != null) {
            intros.add(intro("Order " + NamedValues.value(order.order()), "intro-order-open", order.description()));
        }
        if (family != null) {
            intros.add(intro("Family " + NamedValues.value(family.family()), "intro-family-open", family.description()));
        }
        if (genus != null) {
            intros.add(intro("Genus " + NamedValues.value(genus.genus()), "intro-genus-open", genus.description()));
        }
        return intros;
    }

    // ── Clade pages ──────────────────────────────────────────────────────

    /**
     * A clade's page in the arachnid catalog: its description, the orders placed in it and its narrower
     * clades. Only Arachnida and the clades within it are ours; any other clade redirects to the console that
     * owns it. A slug that is not kebab case, or names no clade, is the not-found page, counted at INFO.
     */
    @GetMapping("/clades/{slug}")
    String cladeDetail(@PathVariable CladeName slug, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("cladeDetail");
        if (methodObserver.arguments(c -> c
                .entityName(slug, "slug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, slug, ORDERS);
        }
        Optional<CladeView> found = treeOfLifeQuery.getByName(slug);
        if (methodObserver.state(c -> c
                .isPresent(found, "clade"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, slug, ORDERS);
        }
        CladeView view = found.get();
        // a malformed view of a known clade cannot be shown: counted, answered as not found, our tree to fix
        if (methodObserver.state(c -> c
                .readModel(view, "cladeView"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notInCatalog(response, model, slug, ORDERS);
        }
        CladeStep clade = view.subject();
        // a checked kebab-case slug, which is why plain concatenation is safe: a plant clade goes to the plants
        // console, any other clade outside Arachnida (other animals, the shared root) to the insects console
        if (clade.region() == CladeRegion.PLANT) {
            return "redirect:/plants/clades/" + NamedValues.value(slug);
        }
        if (clade.region() != CladeRegion.ARACHNID) {
            return "redirect:/insects/clades/" + NamedValues.value(slug);
        }
        // a list answers what it can: a stored order that fails its invariants is counted and left out
        List<ArachnidOrder> orders = Pages.stream(1000, arachnidQuery.orders()::findPage)
                .filter(methodObserver.validState(Level.WARN, (c, order) -> c.namedEntity(order, "order")))
                .filter(order -> slug.equals(order.placedIn()))
                .sorted(Comparator.comparing((ArachnidOrder order) -> NamedValues.value(order.name())))
                .toList();
        Description description = clade.description();
        // a clade page without its description renders the rest of the page: counted, our tree to fix
        boolean described = !methodObserver.state(c -> c
                .valueObject(description, "description"))
                .observe(Level.WARN)
                .isNotValid();
        model.addAttribute("clade", clade);
        model.addAttribute("orders", orders);
        model.addAttribute("childClades", view.children());
        model.addAttribute("breadcrumb", rankPrefix());
        model.addAttribute("cladeTrail", trailOf(view, slug));
        if (described) {
            addDescription(model, description);
        }
        return "arachnids/clades/detail";
    }

    // ── Images ───────────────────────────────────────────────────────────

    /**
     * Streams a stored photo from the {@code "arachnids"} image space, never buffering it whole (PL-16). Names
     * are unique, so the response is cacheable forever. A full store read cap is an uncached 503 with
     * {@code Retry-After}, so the browser retries the one photo.
     */
    @GetMapping("/images/{filename:.+}")
    ResponseEntity<Resource> image(@PathVariable FileName filename) {
        return serve(filename, ImageVariant.PHOTO);
    }

    /** Streams the stored tile of a photo. A photo without a tile is a 404, never the full photo. */
    @GetMapping("/images/tile/{filename:.+}")
    ResponseEntity<Resource> tile(@PathVariable FileName filename) {
        return serve(filename, ImageVariant.TILE);
    }

    private ResponseEntity<Resource> serve(FileName filename, ImageVariant variant) {
        MethodObserver methodObserver = observer.forMethod("serve");
        // A name with a directory part names no stored photo: answered here, before the store refuses it.
        if (methodObserver.arguments(i -> i
                .namedValue(filename, "filename"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound();
        }
        Optional<StoredImage> found;
        try {
            found = imageStore.read("arachnids", filename, variant);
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
        if (methodObserver.state(i -> i
                .isPresent(found, "found"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound();
        }
        StoredImage stored = found.orElseThrow();
        // the store sniffed the media type itself and opens the content: a stored image without either is ours
        // to fix, answered as not found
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
            // a media type the store wrote but Spring cannot parse: ours to fix, answered as not found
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
                    } catch (IOException opened) {
                        // the photo went between the lookup and the stream: counted before Spring answers 500
                        methodObserver.noticeError("contentOpen", opened, Handling.RETHROWN);
                        throw opened;
                    }
                }));
    }

    /** An uncached 404: the photo may be written later, so the miss must not be remembered. */
    private static ResponseEntity<Resource> notFound() {
        return ResponseEntity.notFound()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    // ── Shared ───────────────────────────────────────────────────────────

    /** Renders the four description levels under the attribute names {@code components/description.jte} expects. */
    private void addDescription(Model model, Description description) {
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
    }

    /**
     * Answers a name the catalog does not hold with the not-found page and a 404, linking back to {@code back}.
     * The caller has already observed why (invalid slug or unknown name).
     */
    private static String notInCatalog(HttpServletResponse response, Model model, EntityName name, String back) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("name", NamedValues.value(name));
        model.addAttribute("back", back);
        return "arachnids/not-found";
    }

    /** The page a list asked for, or the first page for a negative one, counted at INFO as the caller's input. */
    private static int pageOrFirst(MethodObserver methodObserver, Integer page) {
        return methodObserver.arguments(i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid()
                ? 0
                : page;
    }

    /**
     * The rank row's prefix every page shares: the steps of the trail to Arachnida that hold a Linnaean rank, each labelled
     * with it (Kingdom Animalia → Phylum Arthropoda → Class Arachnida), so the naturalist can browse up from the kingdom.
     * Arachnida links to the orders catalogue, the other steps to their clade or EOL pages. A tree that does not know
     * Arachnida leaves the row at the plain catalogue link.
     */
    private List<BreadcrumbSegment> rankPrefix() {
        MethodObserver methodObserver = observer.forMethod("rankPrefix");
        List<CladeStep> ancestry = treeOfLifeQuery.ancestry(ARACHNIDA);
        // a tree that does not know Arachnida leaves the rank row at the catalogue link: counted, our tree to fix
        if (methodObserver.state(s -> s
                .notEmpty(ancestry, "arachnidaKnown"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of(root());
        }
        List<CladeStep> ranked = ancestry.stream()
                // a malformed step is left out of the prefix: counted, our tree to fix
                .filter(methodObserver.validState(Level.WARN, (s, step) -> s
                        .valueObject(step, "step")))
                .filter(step -> step.rank().isPresent())
                .toList();
        TreeOfLifeQuery.CladeTreeNode tree = treeOfLifeQuery.tree();
        // a malformed tree offers no way across to the other catalogues: counted, our tree to fix; the row renders on
        boolean treeValid = !methodObserver.state(s -> s
                .readModel(tree, "tree"))
                .observe(Level.WARN)
                .isNotValid();
        return ranked.stream()
                .map(step -> treeValid && step.name() != null
                        ? rankSegment(step).withPeers(peersOf(tree, step.name()))
                        : rankSegment(step))
                .toList();
    }

    /** A ranked step as a rank-row link, labelled with its rank; Arachnida links to the orders catalogue. */
    private static BreadcrumbSegment rankSegment(CladeStep step) {
        return BreadcrumbSegment.link(step.displayName(),
                ARACHNIDA.equals(step.name()) ? ORDERS : ArachnidCladeTree.pageUrl(step),
                step.rank()
                        .map(rank -> rank.name().charAt(0) + rank.name().substring(1).toLowerCase(Locale.ROOT))
                        .orElse(null));
    }

    /** The clades each organism console catalogues, and the catalogue a rank row's menu crosses to for each. */
    private static final Map<CladeName, String> CATALOGUES = Map.of(
            CladeName.of("insecta"), "/insects/orders",
            ARACHNIDA, ORDERS,
            CladeName.of("plantae"), "/plants/orders");

    /**
     * The menu for the rank segment of {@code name}: one link per catalogue in a group of its rank (Class Arachnida
     * offers Insecta, Kingdom Animalia offers Plantae), "Animalia › Insecta" when the catalogue lies below that group.
     */
    private static List<BreadcrumbSegment> peersOf(TreeOfLifeQuery.CladeTreeNode tree, CladeName name) {
        return tree.peerRoutes(name, CATALOGUES.keySet()).stream()
                .map(route -> BreadcrumbSegment.link(route.size() == 1
                                ? route.getFirst().displayName()
                                : route.getFirst().displayName() + " › " + route.getLast().displayName(),
                        CATALOGUES.get(route.getLast().name()), null))
                .toList();
    }
}
