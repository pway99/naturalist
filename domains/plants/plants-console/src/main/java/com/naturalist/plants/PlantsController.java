package com.naturalist.plants;

import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.fieldnotes.Description;
import com.naturalist.fieldnotes.render.DescriptionRenderer;
import com.naturalist.identification.MovableRankPhotos;
import com.naturalist.identification.RankPhotoQuery;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.library.TreeOfLifeQuery.CladeTreeNode;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.plants.cultivar.Cultivar;
import com.naturalist.plants.cultivar.CultivarName;
import com.naturalist.plants.cultivar.CultivarQuery;
import com.naturalist.plants.heritage.SeedLineage;
import com.naturalist.plants.heritage.SeedLineageName;
import com.naturalist.plants.heritage.SeedLineageQuery;
import com.naturalist.plants.management.PlantProgram;
import com.naturalist.plants.management.PlantProgramName;
import com.naturalist.plants.management.PlantProgramQuery;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituent;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituentName;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituentQuery;
import com.naturalist.plants.render.PlantsParagraphCues;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.naturalist.observability.Rules.except;
import static com.naturalist.observability.Rules.only;

@Controller
@RequestMapping("/plants")
public class PlantsController {

    /** The highest journal page that cannot overflow the read's offset; a larger one is read as the first. */
    private static final int MAX_JOURNAL_PAGE = Integer.MAX_VALUE / PageRequest.DEFAULT_CONSOLE_PAGE_SIZE - 1;

    private static final Observer observer = Observer.forClass(PlantsController.class);

    private static final PlantsDomain PLANTS = new PlantsDomain();

    // Written by the app's NaturalistHeaderInterceptor (same literal, by convention).
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    private final PlantQuery plantQuery;
    private final CultivarQuery cultivarQuery;
    private final SeedLineageQuery seedLineageQuery;
    private final PlantProgramQuery plantProgramQuery;
    private final PhytochemicalConstituentQuery phytochemicalConstituentQuery;
    private final TreeOfLifeQuery treeOfLifeQuery;
    private final DescriptionRenderer descriptionRenderer;
    private final JournalQuery journalQuery;
    private final MovableRankPhotos movableRankPhotos;

    PlantsController(PlantQuery plantQuery,
                     CultivarQuery cultivarQuery,
                     SeedLineageQuery seedLineageQuery,
                     PlantProgramQuery plantProgramQuery,
                     PhytochemicalConstituentQuery phytochemicalConstituentQuery,
                     TreeOfLifeQuery treeOfLifeQuery,
                     JournalQuery journalQuery,
                     RankPhotoQuery rankPhotoQuery) {
        this.plantQuery = plantQuery;
        this.cultivarQuery = cultivarQuery;
        this.seedLineageQuery = seedLineageQuery;
        this.plantProgramQuery = plantProgramQuery;
        this.phytochemicalConstituentQuery = phytochemicalConstituentQuery;
        this.treeOfLifeQuery = treeOfLifeQuery;
        this.descriptionRenderer = new DescriptionRenderer(PlantsParagraphCues.CUES);
        this.journalQuery = journalQuery;
        this.movableRankPhotos = new MovableRankPhotos(rankPhotoQuery);
    }

    // ── Plant catalog ────────────────────────────────────────────────────

    // The catalog opens at the top of the rank chain, matching insects
    // (GET /insects -> /insects/orders). Most identifications land above species,
    // so a rank browse is the honest front door; the flat species list moves to
    // /plants/species.
    @GetMapping
    String index() {
        return "redirect:/plants/orders";
    }

    @GetMapping("/species")
    String species(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("species");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<PlantSpecies> speciesRows = plantQuery.species().findPage(request);
        Page<PlantSpecies> plantsPage = methodObserver.state(s -> s.valueObject(speciesRows, "speciesPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(speciesRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "species"))))
                .otherwise(() -> Pages.empty(request));
        model.addAttribute("plantsPage", plantsPage);
        // Roles are a separate cross-rank record, so the badges need a lookup rather than
        // an accessor. Keyed by slug because the template holds a PlantSpecies, not a rank name.
        // A list answers what it can: a stored role that fails its invariants is counted and left out.
        model.addAttribute("ecologicalRoles", Pages.stream(1000, plantQuery.ecologicalRoles()::findPage)
                .filter(methodObserver.validState(Level.WARN, (i, role) -> i.namedEntity(role, "role")))
                .collect(Collectors.toMap(r -> r.plantName().value(), r -> r, (a, b) -> a)));
        model.addAttribute("breadcrumb", plantaeRoot());
        model.addAttribute("cladeTrail", catalogCladeRoot());
        return "plants/list";
    }

    @GetMapping("/{name}")
    String detail(@PathVariable("name") PlantSpeciesName plantName,
                  @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                  HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("detail");
        if (methodObserver.arguments(c -> c
                .entityName(plantName, "plantName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, plantName, "/plants/species");
        }
        Optional<PlantMatch> match = plantQuery.findByName(plantName);
        if (methodObserver.state(c -> c
                .isPresent(match, "plant"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, plantName, "/plants/species");
        }
        PlantMatch found = match.get();
        if (methodObserver.state(c -> c
                .valueObject(found, "match", except(PlantMatch::plant)))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog answered, but with an invalid match: counted to fix, answered as not found. speciesPage
            // checks the plant itself
            return notInCatalog(response, model, plantName, "/plants/species");
        }
        return found.exact()
                ? speciesPage(plantName, found.plant(), journalPageOrFirst(methodObserver, journalPage), request, model, response)
                // both slugs in the redirect are validated names, which is why plain concatenation is safe
                : "redirect:" + pathOf(found.found()) + found.found().value()
                + "?missing=" + NamedValues.value(plantName);
    }

    private static String pathOf(PlantRankName name) {
        return switch (name) {
            case PlantSpeciesName species -> "/plants/";
            case PlantGenusName genus -> "/plants/genera/";
            case PlantFamilyName family -> "/plants/families/";
            case PlantOrderName order -> "/plants/orders/";
        };
    }

    private String speciesPage(PlantSpeciesName plantName, Plant plant, Integer journalPage, HttpServletRequest request,
                               Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("speciesPage");
        if (methodObserver.arguments(c -> c
                .readModel(plant, "plant", only(Plant::species, Plant::features, Plant::children, Plant::role,
                        Plant::images, Plant::cultivars, Plant::programs, Plant::constituents))
                .isTrue(plant, Plant::hasSpecies, "hasSpecies"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, plantName, "/plants/species");
        }
        PlantSpecies species = plant.species().species();
        List<Cultivar> cultivars = plant.cultivars().stream()
                .sorted(Comparator.comparing((Cultivar c) -> NamedValues.value(c.name())))
                .toList();
        List<PlantProgram> programs = plant.programs().stream()
                .sorted(Comparator.comparing((PlantProgram p) -> NamedValues.value(p.name())))
                .toList();
        List<PhytochemicalConstituent> constituents = plant.constituents().stream()
                .sorted(Comparator.comparing((PhytochemicalConstituent c) -> NamedValues.value(c.name())))
                .toList();
        model.addAttribute("plant", species);
        model.addAttribute("ecologicalRole", plant.role());
        model.addAttribute("cultivars", cultivars);
        model.addAttribute("programs", programs);
        model.addAttribute("constituents", constituents);
        model.addAttribute("features", plant.features());
        addImages(request, plant.images().stream().toList(), model);
        // the page's own record is valid, so what is left to fail is the lineage above it
        List<String> unshown = new ArrayList<>();
        if (methodObserver.state(c -> c
                .readModel(plant, "lineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            unshownLineage(plant, unshown, model);
        } else {
            model.addAttribute("breadcrumb", breadcrumbFor(plant, kingdom()));
            model.addAttribute("cladeTrail", cladeTrailFor(plant));
        }
        model.addAttribute("unshownParts", unshown);
        addDescription(model, species.description());
        addRedescribe(model, request, species.description(),
                "/admin/plants/species/" + NamedValues.value(plantName) + "/redescribe");
        addYourJournal(request, plantName, journalPage, "/plants/" + NamedValues.value(plantName), model);
        return "plants/detail";
    }

    // ── Taxonomic breadcrumb ───────────────────────────────────────────────
    // Mirrors the insects console's rank-ladder header. Plants carry no clade in
    // the kernel yet, so the ladder is anchored at the kingdom by hand — Plantae
    // is the plant analogue of the insects breadcrumb's Insecta segment, and its
    // link back to /plants/orders is the click-to-catalog affordance. Ancestry
    // resolution tolerates a missing parent: a gap shortens the trail rather than
    // failing the page, though the fixture FK constraints make gaps unlikely.

    private static final String CATALOG_ROOT = "/plants/orders";

    /** The kingdom segment alone, linking back to the catalogue. Package-private for test. */
    static BreadcrumbSegment plainKingdom() {
        return BreadcrumbSegment.link("Plantae", CATALOG_ROOT, "Kingdom");
    }

    /**
     * The kingdom segment with its menu across to the catalogues of the other kingdoms (Animalia › Insecta,
     * Animalia › Arachnida), read off the tree of life.
     */
    private BreadcrumbSegment kingdom() {
        TreeOfLifeQuery.CladeTreeNode tree = treeOfLifeQuery.tree();
        // a malformed tree offers no way across to the other catalogues: counted, our tree to fix; the row renders on
        if (observer.state("kingdom", s -> s
                .readModel(tree, "tree"))
                .observe(Level.WARN)
                .isNotValid()) {
            return plainKingdom();
        }
        return plainKingdom().withPeers(peersOf(tree, PLANTAE));
    }

    private List<BreadcrumbSegment> plantaeRoot() {
        ArrayList<BreadcrumbSegment> segments = new ArrayList<BreadcrumbSegment>();
        segments.add(kingdom());
        return segments;
    }

    /** The clades each organism console catalogues, and the catalogue a rank row's menu crosses to for each. */
    private static final Map<CladeName, String> CATALOGUES = Map.of(
            CladeName.of("insecta"), "/insects/orders",
            CladeName.of("arachnida"), "/arachnids/orders",
            CladeName.of("plantae"), CATALOG_ROOT);

    /**
     * The menu for the rank segment of {@code name}: one link per catalogue in a group of its rank (Kingdom Plantae
     * offers Animalia › Insecta and Animalia › Arachnida).
     */
    private static List<BreadcrumbSegment> peersOf(TreeOfLifeQuery.CladeTreeNode tree, CladeName name) {
        return tree.peerRoutes(name, CATALOGUES.keySet()).stream()
                .map(route -> BreadcrumbSegment.link(route.size() == 1
                                ? route.getFirst().displayName()
                                : route.getFirst().displayName() + " › " + route.getLast().displayName(),
                        CATALOGUES.get(route.getLast().name()), null))
                .toList();
    }

    /** The plant kingdom: the catalog landing's clade row when no order is placed in the tree. */
    private static final CladeName PLANTAE = CladeName.of("plantae");

    /**
     * The clade-row counterpart to {@link #plantaeRoot()} for a kingdom-level catalog
     * landing (all orders, all families, all species). Rather than stopping at the plant
     * kingdom, the Tree of Life row descends to the deepest clade shared by every
     * catalogued order — for a catalogue of flowering plants that is
     * {@code Eukaryota › Plantae › Angiosperms}. It shortens automatically if a lineage
     * outside that clade is ever added (a conifer, say, would pull the shared ancestor
     * back up to Plantae). The row runs to Eukaryota, the shared root, so the naturalist
     * can cross into the animal kingdom there. The shared clade is read off the clade tree
     * in one read, not one ancestry read per placement.
     */
    private PlantCladeTrail catalogCladeRoot() {
        MethodObserver methodObserver = observer.forMethod("catalogCladeRoot");
        // an order that fails its invariants is counted and left out, so it does not shape the row
        Set<CladeName> placements = Pages.stream(1000, plantQuery.orders()::findPage)
                .filter(methodObserver.validState(Level.WARN, (i, order) -> i.namedEntity(order, "order")))
                .map(PlantOrder::placedIn)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        CladeTreeNode tree = treeOfLifeQuery.tree();
        // a malformed clade tree cannot place the orders: counted, our tree to fix; the row starts at the kingdom
        if (methodObserver.state(s -> s
                .readModel(tree, "tree"))
                .observe(Level.WARN)
                .isNotValid()) {
            return trailTo(PLANTAE, null);
        }
        // a placement naming a clade the tree does not know is our catalog out of step: counted, left out
        List<List<CladeName>> paths = placements.stream()
                .map(placement -> pathTo(tree, placement))
                .filter(methodObserver.validState(Level.WARN, (s, path) -> s.notEmpty(path, "placementKnown")))
                .toList();
        CladeName shared = deepestShared(paths);
        return trailTo(shared == null ? PLANTAE : shared, null);
    }

    /**
     * The clade names from {@code node} down to the clade named {@code target}, both ends included; empty when
     * {@code target} is not in {@code node}'s subtree. Private: its callers hand it a checked tree.
     */
    private static List<CladeName> pathTo(CladeTreeNode node, CladeName target) {
        if (node.name().equals(target)) {
            return List.of(node.name());
        }
        for (CladeTreeNode child : node.children()) {
            List<CladeName> below = pathTo(child, target);
            if (!below.isEmpty()) {
                ArrayList<CladeName> path = new ArrayList<CladeName>();
                path.add(node.name());
                path.addAll(below);
                return path;
            }
        }
        return List.of();
    }

    /**
     * The deepest clade on every one of {@code paths} — their lowest common ancestor — or {@code null} when there
     * are none. Each path runs from the tree's root, so the shared clades are the paths' common prefix.
     */
    private static @Nullable CladeName deepestShared(List<List<CladeName>> paths) {
        if (paths.isEmpty()) {
            return null;
        }
        CladeName shared = null;
        List<CladeName> first = paths.getFirst();
        for (int depth = 0; depth < first.size(); depth++) {
            CladeName candidate = first.get(depth);
            int at = depth;
            if (!paths.stream().allMatch(path -> path.size() > at && path.get(at).equals(candidate))) {
                break;
            }
            shared = candidate;
        }
        return shared;
    }

    /**
     * The Tree of Life row to the clade named {@code name}, sourced from the shared library read model: its steps
     * root → clade, each named step with the narrower clades its hover menu offers. A clade the library holds no
     * view for is our own data out of step, counted to fix; the page still renders, without its Tree of Life row.
     */
    private PlantCladeTrail trailTo(CladeName name, @Nullable CladeName current) {
        MethodObserver methodObserver = observer.forMethod("trailTo");
        Optional<CladeView> found = treeOfLifeQuery.outline(name);
        if (methodObserver.state(c -> c
                .isPresent(found, "cladeViewFound"))
                .observe(Level.WARN)
                .isNotValid()) {
            return PlantCladeTrail.none();
        }
        CladeView view = found.get();
        if (methodObserver.state(c -> c
                .readModel(view, "cladeView"))
                .observe(Level.WARN)
                .isNotValid()) {
            return PlantCladeTrail.none();
        }
        return trailOf(view, current);
    }

    /** The row to {@code view}'s clade, all read off the view. The caller has checked {@code view}. */
    private static PlantCladeTrail trailOf(CladeView view, @Nullable CladeName current) {
        ArrayList<CladeStep> steps = new ArrayList<CladeStep>(view.cladeAncestry());
        steps.add(view.subject());
        return new PlantCladeTrail(steps, view.lineage(), view.narrower(), current);
    }

    private static BreadcrumbSegment orderLink(PlantOrder order) {
        return BreadcrumbSegment.link(NamedValues.value(order.order()),
                "/plants/orders/" + NamedValues.value(order.name()), "Order");
    }

    private static BreadcrumbSegment familyLink(PlantFamily family) {
        return BreadcrumbSegment.link(NamedValues.value(family.family()),
                "/plants/families/" + NamedValues.value(family.name()), "Family");
    }

    private static BreadcrumbSegment genusLink(PlantGenus genus) {
        return BreadcrumbSegment.link(NamedValues.value(genus.genus()),
                "/plants/genera/" + NamedValues.value(genus.name()), "Genus");
    }

    /**
     * The taxonomic breadcrumb for a resolved {@link Plant}, read straight off its rank
     * chain — the {@code kingdom} segment, a link per ancestor, the subject rank as the current segment.
     * Replaces the former per-rank re-query helpers now that the read model carries the
     * ancestry. A missing ancestor (null view) shortens the trail rather than failing. Package-private for test.
     */
    static List<BreadcrumbSegment> breadcrumbFor(Plant plant, BreadcrumbSegment kingdom) {
        observer.arguments("breadcrumbFor", c -> c
                .readModel(plant, "plant", except(Plant::children))
                .notNull(kingdom, "kingdom"))
                .throwWhenInvalid();
        List<BreadcrumbSegment> segments = new ArrayList<BreadcrumbSegment>();
        segments.add(kingdom);
        boolean speciesSubject = plant.species() != null;
        boolean genusSubject = !speciesSubject && plant.genus() != null;
        boolean familySubject = !speciesSubject && !genusSubject && plant.family() != null;

        boolean orderIsAncestor = plant.family() != null || plant.genus() != null || plant.species() != null;
        if (plant.order() != null && orderIsAncestor) {
            segments.add(orderLink(plant.order().order()));
        }
        if (plant.family() != null && !familySubject) {
            segments.add(familyLink(plant.family().family()));
        }
        if (plant.genus() != null && !genusSubject) {
            segments.add(genusLink(plant.genus().genus()));
        }
        if (speciesSubject) {
            String genusEpithet = plant.genus() != null ? NamedValues.value(plant.genus().genus().genus()) + " " : "";
            segments.add(BreadcrumbSegment.current(
                    genusEpithet + NamedValues.value(plant.species().species().epithet()), "Species"));
        } else if (genusSubject) {
            segments.add(BreadcrumbSegment.current(NamedValues.value(plant.genus().genus().genus()), "Genus"));
        } else if (familySubject) {
            segments.add(BreadcrumbSegment.current(NamedValues.value(plant.family().family().family()), "Family"));
        } else if (plant.order() != null) {
            segments.add(BreadcrumbSegment.current(NamedValues.value(plant.order().order().order()), "Order"));
        }
        return segments;
    }

    /**
     * The page's lineage failed its own rules: it is named as unshown, with the malformed ancestor when there is one, so
     * that someone reading the page can correct it. The page is placed only within the kingdom.
     */
    private void unshownLineage(Plant plant, List<String> unshown, Model model) {
        unshown.add(malformedAncestor(plant)
                .map(name -> "lineage (" + name.rank().label() + " — " + name.value() + ")")
                .orElse("lineage"));
        model.addAttribute("breadcrumb", List.of(kingdom()));
        model.addAttribute("cladeTrail", PlantCladeTrail.none());
    }

    /** The first ancestor whose name is malformed, reading up from the genus. The lineage check has counted it. */
    private static Optional<PlantRankName> malformedAncestor(Plant plant) {
        PlantGenus genus = plant.genus() == null ? null : plant.genus().genus();
        PlantFamily family = plant.family() == null ? null : plant.family().family();
        return Stream.<PlantRankName>of(
                genus == null ? null : genus.familyName(),
                family == null ? null : family.orderName())
                .filter(name -> name instanceof EntityName slug && slug.isNotValid())
                .findFirst();
    }

    /**
     * The tree-of-life clade row for a resolved {@link Plant}: the lineage from the plant
     * kingdom down to the order's {@code placedIn} clade. Read off {@code plant.order()}
     * (present for every rank via the resolved ancestry); empty when the order carries no
     * placement. Plant clades are supra-ordinal, so lower ranks resolve through the order.
     */
    private PlantCladeTrail cladeTrailFor(Plant plant) {
        if (plant.order() == null) {
            return PlantCladeTrail.none();
        }
        CladeName placedIn = plant.order().order().placedIn();
        if (placedIn == null) {
            return PlantCladeTrail.none();
        }
        return trailTo(placedIn, null);
    }

    // ── Rank pages ────────────────────────────────────────────────────────

    @GetMapping("/orders")
    String orderList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("orderList");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<PlantOrder> orderRows = plantQuery.orders().findPage(request);
        Page<PlantOrder> ordersPage = methodObserver.state(s -> s.valueObject(orderRows, "orderPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(orderRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "order"))))
                .otherwise(() -> Pages.empty(request));
        model.addAttribute("ordersPage", ordersPage);
        model.addAttribute("breadcrumb", plantaeRoot());
        model.addAttribute("cladeTrail", catalogCladeRoot());
        return "plants/orders/list";
    }

    @GetMapping("/orders/{name}")
    String orderDetail(@PathVariable("name") PlantOrderName orderName,
                       @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("orderDetail");
        if (methodObserver.arguments(c -> c
                .entityName(orderName, "orderName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, orderName, "/plants/orders");
        }
        Optional<Plant> plant = plantQuery.getByName(orderName);
        return methodObserver.state(c -> c
                .isPresent(plant, "plant"))
                .observe(Level.INFO)
                .whenNotValid(() -> notInCatalog(response, model, orderName, "/plants/orders"))
                .otherwise(() -> orderPage(orderName, plant.get(), journalPageOrFirst(methodObserver, journalPage), request, model, response));
    }

    private String orderPage(PlantOrderName orderName, Plant plant, Integer journalPage, HttpServletRequest request,
                             Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("orderPage");
        if (methodObserver.arguments(c -> c
                .readModel(plant, "plant", except(Plant::children))
                .whenNotNull(plant, p -> p.notNull(plant.children(), "plant.children"))
                .isTrue(plant, Plant::hasOrder, "hasOrder"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, orderName, "/plants/orders");
        }
        PlantOrder order = plant.order().order();
        model.addAttribute("order", order);
        // a child that fails its own rules is counted and left out: the rest of the page stands
        model.addAttribute("children", plant.children().stream()
                .filter(methodObserver.validArguments(Level.WARN, (c, child) -> c.readModel(child, "child")))
                .toList());
        model.addAttribute("features", plant.features());
        addImages(request, plant.images().stream().toList(), model);
        model.addAttribute("breadcrumb", breadcrumbFor(plant, kingdom()));
        model.addAttribute("cladeTrail", cladeTrailFor(plant));
        addDescription(model, order.description());
        addRedescribe(model, request, order.description(),
                "/admin/plants/orders/" + NamedValues.value(orderName) + "/redescribe");
        addYourJournal(request, orderName, journalPage, "/plants/orders/" + NamedValues.value(orderName), model);
        return "plants/orders/detail";
    }

    // ── Clade pages (the tree-of-life driving plant queries) ─────────────

    /**
     * A clade's page in the plant catalog: its four-level description plus the plant
     * orders placed in it, and its narrower child clades to drill further in. This is
     * the plants-domain counterpart to the shared {@code /clades/{slug}} tree-of-life
     * page — where that one lists child clades, this one lists plant orders — so the
     * Tree of Life breadcrumb navigates plant records and never leaves the console.
     * Animal clades redirect to their console (arachnid clades to arachnids, the rest to insects). A slug that is
     * not kebab case, or names no clade, is the not-found page, each counted at INFO: a stale link or a probe,
     * nothing of ours to fix (standards B1).
     */
    @GetMapping("/clades/{slug}")
    String cladeDetail(@PathVariable CladeName slug, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("cladeDetail");
        if (methodObserver.arguments(c -> c
                .entityName(slug, "slug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, slug, "/plants/orders");
        }
        Optional<CladeView> found = treeOfLifeQuery.getByName(slug);
        if (methodObserver.state(c -> c
                .isPresent(found, "clade"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, slug, "/plants/orders");
        }
        CladeView view = found.get();
        // a malformed view of a known clade cannot be shown: counted, answered as not found, our tree to fix
        if (methodObserver.state(c -> c
                .readModel(view, "cladeView"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notInCatalog(response, model, slug, "/plants/orders");
        }
        CladeStep clade = view.subject();
        // a checked kebab-case slug, which is why plain concatenation is safe:
        // an arachnid or a vertebrate clade goes to its own console, any other animal clade to the insects console
        if (clade.region() == CladeRegion.ARACHNID) {
            return "redirect:/arachnids/clades/" + NamedValues.value(slug);
        }
        if (clade.region() == CladeRegion.VERTEBRATE) {
            return "redirect:/vertebrates/clades/" + NamedValues.value(slug);
        }
        if (clade.region() == CladeRegion.ANIMAL) {
            return "redirect:/insects/clades/" + NamedValues.value(slug);
        }
        Description description = clade.description();
        // a clade page without its description renders the rest of the page: counted, our tree to fix
        boolean described = !methodObserver.state(c -> c
                .valueObject(description, "description"))
                .observe(Level.WARN)
                .isNotValid();
        model.addAttribute("clade", clade);
        model.addAttribute("orders", ordersPlacedAt(slug));
        model.addAttribute("childClades", view.children());
        model.addAttribute("breadcrumb", plantaeRoot());
        model.addAttribute("cladeTrail", trailOf(view, slug));
        if (described) {
            addDescription(model, description);
        }
        return "plants/clades/detail";
    }

    /**
     * The catalogued orders placed directly at the clade named {@code clade} (its exact placement).
     * Internal clades hold none — their orders live in the narrower clades below,
     * reached through the breadcrumb dropdowns.
     */
    private List<PlantOrder> ordersPlacedAt(CladeName clade) {
        // a list answers what it can: a stored order that fails its invariants is counted and left out
        return Pages.stream(1000, plantQuery.orders()::findPage)
                .filter(observer.validState("ordersPlacedAt", Level.WARN, (i, order) -> i.namedEntity(order, "order")))
                .filter(order -> clade.equals(order.placedIn()))
                .sorted(Comparator.comparing((PlantOrder order) -> NamedValues.value(order.name())))
                .toList();
    }

    @GetMapping("/families")
    String familyList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("familyList");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<PlantFamily> familyRows = plantQuery.families().findPage(request);
        Page<PlantFamily> familiesPage = methodObserver.state(s -> s.valueObject(familyRows, "familyPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(familyRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "family"))))
                .otherwise(() -> Pages.empty(request));
        model.addAttribute("familiesPage", familiesPage);
        model.addAttribute("breadcrumb", plantaeRoot());
        model.addAttribute("cladeTrail", catalogCladeRoot());
        return "plants/families/list";
    }

    @GetMapping("/families/{name}")
    String familyDetail(@PathVariable("name") PlantFamilyName familyName,
                        @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("familyDetail");
        if (methodObserver.arguments(c -> c
                .entityName(familyName, "familyName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, familyName, "/plants/families");
        }
        Optional<Plant> plant = plantQuery.getByName(familyName);
        return methodObserver.state(c -> c
                .isPresent(plant, "plant"))
                .observe(Level.INFO)
                .whenNotValid(() -> notInCatalog(response, model, familyName, "/plants/families"))
                .otherwise(() -> familyPage(familyName, plant.get(), journalPageOrFirst(methodObserver, journalPage), request, model, response));
    }

    private String familyPage(PlantFamilyName familyName, Plant plant, Integer journalPage, HttpServletRequest request,
                              Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("familyPage");
        if (methodObserver.arguments(c -> c
                .readModel(plant, "plant", except(Plant::children))
                .whenNotNull(plant, p -> p.notNull(plant.children(), "plant.children"))
                .isTrue(plant, Plant::hasFamily, "hasFamily"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, familyName, "/plants/families");
        }
        PlantFamily family = plant.family().family();
        model.addAttribute("family", family);
        // a child that fails its own rules is counted and left out: the rest of the page stands
        model.addAttribute("children", plant.children().stream()
                .filter(methodObserver.validArguments(Level.WARN, (c, child) -> c.readModel(child, "child")))
                .toList());
        model.addAttribute("features", plant.features());
        addImages(request, plant.images().stream().toList(), model);
        model.addAttribute("breadcrumb", breadcrumbFor(plant, kingdom()));
        model.addAttribute("cladeTrail", cladeTrailFor(plant));
        addDescription(model, family.description());
        addRedescribe(model, request, family.description(),
                "/admin/plants/families/" + NamedValues.value(familyName) + "/redescribe");
        addYourJournal(request, familyName, journalPage, "/plants/families/" + NamedValues.value(familyName), model);
        return "plants/families/detail";
    }

    @GetMapping("/genera/{name}")
    String genusDetail(@PathVariable("name") PlantGenusName genusName,
                       @RequestParam(name = "missing", required = false) @Nullable PlantSpeciesName missing,
                       @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("genusDetail");
        if (methodObserver.arguments(c -> c
                .entityName(genusName, "genusName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, genusName, "/plants/orders");
        }
        // an invalid "missing" is dropped, not refused: the genus page still answers
        boolean missingUsable = !methodObserver.arguments(c -> c
                .entityNameOrNull(missing, "missing"))
                .observe(Level.INFO)
                .isNotValid();
        // only a valid missing can be asked its genus; a valid one of another genus is dropped too
        boolean missingOfThisGenus = missingUsable && missing != null
                && PlantMatch.genusOf(missing).equals(genusName);
        if (missingUsable && missing != null) {
            methodObserver.state(c -> c
                    .isTrue(missingOfThisGenus, "missingIsOfGenus"))
                    .observe(Level.INFO);
        }
        Optional<Plant> plant = plantQuery.getByName(genusName);
        return methodObserver.state(c -> c
                .isPresent(plant, "plant"))
                .observe(Level.INFO)
                .whenNotValid(() -> notInCatalog(response, model, genusName, "/plants/orders"))
                .otherwise(() -> genusPage(genusName, plant.get(), missingOfThisGenus ? missing : null,
                        journalPageOrFirst(methodObserver, journalPage),
                        request, model, response));
    }

    private String genusPage(PlantGenusName genusName, Plant plant, @Nullable PlantSpeciesName missing,
                             Integer journalPage, HttpServletRequest request, Model model,
                             HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("genusPage");
        if (methodObserver.arguments(c -> c
                .readModel(plant, "plant", only(Plant::genus, Plant::features, Plant::role, Plant::images,
                        Plant::cultivars, Plant::programs, Plant::constituents))
                .whenNotNull(plant, p -> p.notNull(plant.children(), "plant.children"))
                .isTrue(plant, Plant::hasGenus, "hasGenus"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, genusName, "/plants/orders");
        }
        PlantGenus genus = plant.genus().genus();
        model.addAttribute("genus", genus);
        if (missing != null) {
            model.addAttribute("missing", missing);
        }
        // no family when the lineage is broken: the page shows the genus without its family's common name
        model.addAttribute("family", plant.family() == null ? null : plant.family().family());
        // a child that fails its own rules is counted and left out: the rest of the page stands
        model.addAttribute("children", plant.children().stream()
                .filter(methodObserver.validArguments(Level.WARN, (c, child) -> c.readModel(child, "child")))
                .toList());
        model.addAttribute("features", plant.features());
        addImages(request, plant.images().stream().toList(), model);
        // the page's own record is valid, so what is left to fail is the lineage above it
        List<String> unshown = new ArrayList<>();
        if (methodObserver.state(c -> c
                .readModel(plant, "lineage", except(Plant::children)))
                .observe(Level.WARN)
                .isNotValid()) {
            unshownLineage(plant, unshown, model);
        } else {
            model.addAttribute("breadcrumb", breadcrumbFor(plant, kingdom()));
            model.addAttribute("cladeTrail", cladeTrailFor(plant));
        }
        model.addAttribute("unshownParts", unshown);
        addDescription(model, genus.description());
        addRedescribe(model, request, genus.description(),
                "/admin/plants/genera/" + NamedValues.value(genusName) + "/redescribe");
        addYourJournal(request, genusName, journalPage, "/plants/genera/" + NamedValues.value(genusName), model);
        return "plants/genera/detail";
    }

    private static Optional<NaturalistName> currentNaturalist(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank() ? Optional.of(NaturalistName.of(s)) : Optional.empty();
    }

    /** The page of the journal a request asks for; one that is no page is counted at INFO and read as the first. */
    private static Integer journalPageOrFirst(MethodObserver methodObserver, Integer journalPage) {
        return methodObserver.arguments(i -> i
                .atLeast(journalPage, 0, "journalPage")
                .atMost(journalPage, MAX_JOURNAL_PAGE, "journalPage"))
                .observe(Level.INFO)
                .isNotValid() ? 0 : journalPage;
    }

    /**
     * The rank page's private section, "Your journal (only you see this)", for the signed-in naturalist: one page of
     * their own sightings with exactly this rank as a participant, newest first, in one read, and the photos of them
     * tagged with it, in one more. Signed out, nothing is read and the page has no section. A stored sighting or photo
     * that fails its rules is counted at WARN and left out;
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
        EntityRef subject = new EntityRef(PLANTS, rank);
        PageRequest pageRequest = PageRequest.console(journalPage);
        Page<Sighting> sightingRows =
                journalQuery.sightings().forNaturalistAndParticipant(me.get(), subject, pageRequest);
        Page<Sighting> sightings = methodObserver.state(s -> s.valueObject(sightingRows, "sightingPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(sightingRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "sighting"))))
                .otherwise(() -> Pages.empty(pageRequest));
        Set<SightingId> ids = sightings.content().stream().map(Sighting::id).collect(Collectors.toSet());
        List<SightingPhoto> photos = ids.isEmpty() ? List.of() : journalQuery.photos().forSightings(ids).stream()
                .filter(methodObserver.validState(Level.WARN, (c, photo) -> c.namedEntity(photo, "sightingPhoto")))
                .filter(photo -> photo.shows().contains(subject))
                .toList();
        model.addAttribute("yourJournal", new PlantJournalSection(sightings, photos, pageUrl, subject));
    }

    // ── Cultivars ─────────────────────────────────────────────────────────

    @GetMapping("/cultivars/{name}")
    String cultivarDetail(@PathVariable("name") CultivarName cultivarName,
                          HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("cultivarDetail");
        if (methodObserver.arguments(c -> c
                .entityName(cultivarName, "cultivarName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, cultivarName, "/plants/species");
        }
        Optional<Cultivar> cultivar = cultivarQuery.getByName(cultivarName);
        return methodObserver.state(c -> c
                .isPresent(cultivar, "cultivar"))
                .observe(Level.INFO)
                .whenNotValid(() -> notInCatalog(response, model, cultivarName, "/plants/species"))
                .otherwise(() -> cultivarPage(cultivarName, cultivar.get(), model, response));
    }

    private String cultivarPage(CultivarName cultivarName, Cultivar cultivar,
                                Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("cultivarPage");
        if (methodObserver.arguments(c -> c
                .namedEntity(cultivar, "cultivar"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, cultivarName, "/plants/species");
        }
        // a list answers what it can: a stored lineage that fails its invariants is counted and left out
        List<SeedLineage> lineages = seedLineageQuery.forCultivarName(cultivar.name()).stream()
                .filter(methodObserver.validState(Level.WARN, (c, lineage) -> c.namedEntity(lineage, "lineage")))
                .sorted(Comparator.comparing((SeedLineage s) -> NamedValues.value(s.name())))
                .toList();
        model.addAttribute("cultivar", cultivar);
        model.addAttribute("lineages", lineages);
        return "plants/cultivars/detail";
    }

    // ── Seed lineages ────────────────────────────────────────────────────

    @GetMapping("/lineages/{name}")
    String lineageDetail(@PathVariable("name") SeedLineageName lineageName,
                         HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("lineageDetail");
        if (methodObserver.arguments(c -> c
                .entityName(lineageName, "lineageName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, lineageName, "/plants/species");
        }
        Optional<SeedLineage> lineage = seedLineageQuery.getByName(lineageName);
        return methodObserver.state(c -> c
                .isPresent(lineage, "lineage"))
                .observe(Level.INFO)
                .whenNotValid(() -> notInCatalog(response, model, lineageName, "/plants/species"))
                .otherwise(() -> lineagePage(lineageName, lineage.get(), model, response));
    }

    private String lineagePage(SeedLineageName lineageName, SeedLineage lineage,
                               Model model, HttpServletResponse response) {
        if (observer.arguments("lineagePage", c -> c
                .namedEntity(lineage, "lineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, lineageName, "/plants/species");
        }
        model.addAttribute("lineage", lineage);
        return "plants/lineages/detail";
    }

    // ── Plant programs ───────────────────────────────────────────────────

    @GetMapping("/programs/{name}")
    String programDetail(@PathVariable("name") PlantProgramName programName,
                         HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("programDetail");
        if (methodObserver.arguments(c -> c
                .entityName(programName, "programName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, programName, "/plants/species");
        }
        Optional<PlantProgram> program = plantProgramQuery.getByName(programName);
        return methodObserver.state(c -> c
                .isPresent(program, "program"))
                .observe(Level.INFO)
                .whenNotValid(() -> notInCatalog(response, model, programName, "/plants/species"))
                .otherwise(() -> programPage(programName, program.get(), model, response));
    }

    private String programPage(PlantProgramName programName, PlantProgram program,
                               Model model, HttpServletResponse response) {
        if (observer.arguments("programPage", c -> c
                .namedEntity(program, "program"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, programName, "/plants/species");
        }
        model.addAttribute("program", program);
        return "plants/programs/detail";
    }

    // ── Phytochemistry ───────────────────────────────────────────────────

    @GetMapping("/phytochemistry")
    String phytochemistryList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        MethodObserver methodObserver = observer.forMethod("phytochemistryList");
        PageRequest request = PageRequest.console(pageOrFirst(methodObserver, page));
        Page<PhytochemicalConstituent> constituentRows = phytochemicalConstituentQuery.findPage(request);
        Page<PhytochemicalConstituent> constituentsPage = methodObserver
                .state(s -> s.valueObject(constituentRows, "constituentPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(constituentRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "constituent"))))
                .otherwise(() -> Pages.empty(request));
        model.addAttribute("constituentsPage", constituentsPage);
        return "plants/phytochemistry/list";
    }

    @GetMapping("/phytochemistry/{name}")
    String constituentDetail(@PathVariable("name") PhytochemicalConstituentName constituentName,
                             HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("constituentDetail");
        if (methodObserver.arguments(c -> c
                .entityName(constituentName, "constituentName"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, constituentName, "/plants/phytochemistry");
        }
        Optional<PhytochemicalConstituent> constituent = phytochemicalConstituentQuery.getByName(constituentName);
        return methodObserver.state(c -> c
                .isPresent(constituent, "constituent"))
                .observe(Level.INFO)
                .whenNotValid(() -> notInCatalog(response, model, constituentName, "/plants/phytochemistry"))
                .otherwise(() -> constituentPage(constituentName, constituent.get(), model, response));
    }

    private String constituentPage(PhytochemicalConstituentName constituentName, PhytochemicalConstituent constituent,
                                   Model model, HttpServletResponse response) {
        if (observer.arguments("constituentPage", c -> c
                .namedEntity(constituent, "constituent"))
                .observe(Level.WARN)
                .isNotValid()) {
            // the catalog holds it, but the stored record is invalid: counted to fix, answered as not found
            return notInCatalog(response, model, constituentName, "/plants/phytochemistry");
        }
        model.addAttribute("constituent", constituent);
        return "plants/phytochemistry/detail";
    }

    // ── Shared ───────────────────────────────────────────────────────────

    /**
     * The page's photos, and which of them the viewer may move to the organism they really show: those get the
     * "Wrong organism?" link. The notice a move leaves arrives as a flash attribute the template reads by name.
     */
    private void addImages(HttpServletRequest request,
                           List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> images,
                           Model model) {
        model.addAttribute("images", images);
        model.addAttribute("movable", movableRankPhotos.among(images,
                Boolean.TRUE.equals(request.getAttribute("naturalistAdmin")), currentNaturalist(request).orElse(null),
                ids -> plantQuery.observations().findByNameSet(ids).stream()));
    }

    /**
     * Offers an admin the Redescribe button when {@code description} is still the placeholder: the admin flag is the
     * request attribute the app's header interceptor publishes. The notice a redescribe leaves arrives as a flash
     * attribute the template reads by name.
     */
    private static void addRedescribe(Model model, HttpServletRequest request, Description description,
                                      String action) {
        boolean admin = Boolean.TRUE.equals(request.getAttribute("naturalistAdmin"));
        model.addAttribute("canRedescribe", admin && description.isPlaceholderText());
        model.addAttribute("redescribeAction", action);
    }

    /**
     * Renders the four Durrell levels onto the model under the attribute names
     * {@code components/description.jte} expects.
     */
    private void addDescription(Model model, Description description) {
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
    }

    /**
     * Answers a request for a name the catalog does not hold with the not-found page and a 404, linking back to
     * the list {@code back}. The caller has already observed why (invalid slug or unknown name).
     */
    private static String notInCatalog(HttpServletResponse response, Model model, EntityName name, String back) {
        return notInCatalog(response, model, NamedValues.value(name), back);
    }

    /** {@link #notInCatalog(HttpServletResponse, Model, EntityName, String)} for a slug that is not a named value. */
    private static String notInCatalog(HttpServletResponse response, Model model, String name, String back) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("name", name);
        model.addAttribute("back", back);
        return "plants/not-found";
    }

    /**
     * The page a list endpoint asked for, or the first page when it asked for a negative one. The
     * refusal is the caller's input, so it is counted at INFO under the endpoint's method.
     */
    private static int pageOrFirst(MethodObserver methodObserver, Integer page) {
        return methodObserver.arguments(i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid()
                ? 0
                : page;
    }
}
