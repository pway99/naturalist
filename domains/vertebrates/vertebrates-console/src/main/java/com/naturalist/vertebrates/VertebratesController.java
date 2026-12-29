package com.naturalist.vertebrates;

import com.naturalist.identification.RankPhotoQuery;
import com.naturalist.identification.MovableRankPhotos;
import jakarta.servlet.http.HttpServletRequest;
import com.naturalist.vertebrates.VertebrateEntityCollections.ImageGallery;
import com.naturalist.observation.OrganismImage;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.data.EntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.fieldnotes.render.DescriptionRenderer;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.CitationQuery;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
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
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The birds and reptiles pages: a list for each group, a page for every rank, and the clades from Vertebrata down. A rank
 * page reads its ancestry once, upward from its subject. It shows a fact because the fact is recorded, never because of
 * the group; only the breadcrumb and the reptile's safety notice ask which group a rank is in.
 */
@Controller
public class VertebratesController {

    private static final Observer observer = Observer.forClass(VertebratesController.class);

    private static final VertebratesDomain VERTEBRATES = new VertebratesDomain();

    private static final CladeName AVES = CladeName.of("aves");
    private static final CladeName REPTILIA = CladeName.of("reptilia");

    /** How many orders one clade page reads at a time; every order is read. */
    private static final int CLADE_PAGE_SIZE = 1000;

    /** The request attribute the app names the signed-in naturalist by. */
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    /** The request attribute the app says an admin is signed in by. */
    private static final String ADMIN_ATTRIBUTE = "naturalistAdmin";

    /** The highest journal page that cannot overflow the read's offset; a larger one is read as the first. */
    private static final int MAX_JOURNAL_PAGE = Integer.MAX_VALUE / PageRequest.DEFAULT_CONSOLE_PAGE_SIZE - 1;

    private final VertebrateQuery vertebrateQuery;
    private final TreeOfLifeQuery treeOfLifeQuery;
    private final CitationAssociationQuery citationAssociationQuery;
    private final CitationQuery citationQuery;
    private final JournalQuery journalQuery;
    private final MovableRankPhotos movableRankPhotos;
    private final DescriptionRenderer descriptionRenderer = new DescriptionRenderer(List.of());

    VertebratesController(VertebrateQuery vertebrateQuery, TreeOfLifeQuery treeOfLifeQuery,
                          CitationAssociationQuery citationAssociationQuery, CitationQuery citationQuery,
                          JournalQuery journalQuery, RankPhotoQuery rankPhotoQuery) {
        this.vertebrateQuery = vertebrateQuery;
        this.treeOfLifeQuery = treeOfLifeQuery;
        this.citationAssociationQuery = citationAssociationQuery;
        this.citationQuery = citationQuery;
        this.journalQuery = journalQuery;
        this.movableRankPhotos = new MovableRankPhotos(rankPhotoQuery);
    }

    // ── Lists ────────────────────────────────────────────────────────────

    /** Both groups, and where they meet on the tree of life. */
    @GetMapping("/vertebrates")
    String home(Model model) {
        model.addAttribute("cladeTrail", trailTo(REPTILIA));
        return "vertebrates/home";
    }

    @GetMapping("/birds")
    String birds(Model model) {
        return group(VertebrateGroup.BIRD, model);
    }

    @GetMapping("/reptiles")
    String reptiles(Model model) {
        return group(VertebrateGroup.REPTILE, model);
    }

    /** One group in sections, each rank below its orders read in one batch. A stored rank that fails its rules is left out. */
    private String group(VertebrateGroup group, Model model) {
        MethodObserver methodObserver = observer.forMethod("group");
        List<VertebrateOrder> orders = vertebrateQuery.orders().forGroup(group).stream()
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "order")))
                .toList();
        List<VertebrateFamily> families = orders.isEmpty() ? List.of() : vertebrateQuery.families()
                .forOrderNames(orders.stream().map(VertebrateOrder::name).collect(Collectors.toSet())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "family")))
                .toList();
        List<VertebrateGenus> genera = families.isEmpty() ? List.of() : vertebrateQuery.genera()
                .forFamilyNames(families.stream().map(VertebrateFamily::name).collect(Collectors.toSet())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "genus")))
                .toList();
        List<VertebrateSpecies> species = genera.isEmpty() ? List.of() : vertebrateQuery.species()
                .forGenusNames(genera.stream().map(VertebrateGenus::name).collect(Collectors.toSet())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "species")))
                .toList();
        model.addAttribute("listing", GroupListing.of(orders, families, genera, species));
        model.addAttribute("cladeTrail", trailTo(cladeOf(group)));
        return switch (group) {
            case BIRD -> "vertebrates/birds";
            case REPTILE -> "vertebrates/reptiles";
        };
    }

    @GetMapping("/vertebrates/orders")
    String orderList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        return rankList("orders", page, vertebrateQuery.orders(), RankView::of, model);
    }

    @GetMapping("/vertebrates/families")
    String familyList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        return rankList("families", page, vertebrateQuery.families(), RankView::of, model);
    }

    @GetMapping("/vertebrates/genera")
    String genusList(@RequestParam(defaultValue = "0") Integer page, Model model) {
        return rankList("genera", page, vertebrateQuery.genera(), RankView::of, model);
    }

    /** One page of a rank's records by name; {@code plural} is both its address and its heading. */
    private <N extends EntityName, E extends NamedEntity<N>, C extends BehavioralCollection<E>> String rankList(
            String plural, Integer page, EntityQuery<N, E, C> query, Function<E, RankView> view, Model model) {
        MethodObserver methodObserver = observer.forMethod("rankList");
        int asked = methodObserver.arguments(i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid() ? 0 : page;
        PageRequest request = PageRequest.console(asked);
        Page<E> rows = query.findPage(request);
        Page<E> shown = methodObserver.state(s -> s.valueObject(rows, "rankPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(rows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "rank"))))
                .otherwise(() -> Pages.empty(request));
        model.addAttribute("plural", plural);
        model.addAttribute("ranks", new Page<>(shown.content().stream().map(view).toList(), shown.pageNumber(),
                shown.pageSize(), shown.pagesAheadKnown(), shown.moreBeyondLookahead()));
        return "vertebrates/ranks";
    }

    // ── Rank pages ───────────────────────────────────────────────────────

    @GetMapping("/vertebrates/orders/{name}")
    String orderDetail(@PathVariable("name") VertebrateOrderName orderName,
                       @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        Optional<VertebrateOrder> found = known("orderDetail", orderName, vertebrateQuery.orders());
        if (found.isEmpty()) {
            return notInCatalog(response, model, orderName);
        }
        VertebrateOrder order = found.get();
        List<RankView> families = vertebrateQuery.families().forOrderName(orderName).stream()
                .filter(observer.validState("orderDetail", Level.WARN, (s, row) -> s.namedEntity(row, "family")))
                .map(RankView::of)
                .toList();
        return rankPage(RankView.of(order), order, null, null, "Families in this order", families, journalPage, request, model);
    }

    @GetMapping("/vertebrates/families/{name}")
    String familyDetail(@PathVariable("name") VertebrateFamilyName familyName,
                        @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        Optional<VertebrateFamily> found = known("familyDetail", familyName, vertebrateQuery.families());
        if (found.isEmpty()) {
            return notInCatalog(response, model, familyName);
        }
        VertebrateFamily family = found.get();
        VertebrateOrder order = parent(vertebrateQuery.orders().getByName(family.orderName()), "order");
        List<RankView> genera = vertebrateQuery.genera().forFamilyName(familyName).stream()
                .filter(observer.validState("familyDetail", Level.WARN, (s, row) -> s.namedEntity(row, "genus")))
                .map(RankView::of)
                .toList();
        return rankPage(RankView.of(family), order, family, null, "Genera in this family", genera, journalPage, request, model);
    }

    @GetMapping("/vertebrates/genera/{name}")
    String genusDetail(@PathVariable("name") VertebrateGenusName genusName,
                       @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        Optional<VertebrateGenus> found = known("genusDetail", genusName, vertebrateQuery.genera());
        if (found.isEmpty()) {
            return notInCatalog(response, model, genusName);
        }
        VertebrateGenus genus = found.get();
        VertebrateFamily family = parent(vertebrateQuery.families().getByName(genus.familyName()), "family");
        VertebrateOrder order = family == null
                ? null
                : parent(vertebrateQuery.orders().getByName(family.orderName()), "order");
        List<RankView> species = vertebrateQuery.species().forGenusName(genusName).stream()
                .filter(observer.validState("genusDetail", Level.WARN, (s, row) -> s.namedEntity(row, "species")))
                .map(one -> RankView.of(one, genus))
                .toList();
        return rankPage(RankView.of(genus), order, family, genus, "Species in this genus", species, journalPage, request, model);
    }

    @GetMapping("/vertebrates/{name}")
    String speciesDetail(@PathVariable("name") VertebrateSpeciesName speciesName,
                         @RequestParam(name = "journalPage", defaultValue = "0") Integer journalPage,
                         HttpServletRequest request, HttpServletResponse response, Model model) {
        Optional<VertebrateSpecies> found = known("speciesDetail", speciesName, vertebrateQuery.species());
        if (found.isEmpty()) {
            return notInCatalog(response, model, speciesName);
        }
        VertebrateSpecies species = found.get();
        VertebrateGenus genus = parent(vertebrateQuery.genera().getByName(species.genusName()), "genus");
        VertebrateFamily family = genus == null
                ? null
                : parent(vertebrateQuery.families().getByName(genus.familyName()), "family");
        VertebrateOrder order = family == null
                ? null
                : parent(vertebrateQuery.orders().getByName(family.orderName()), "order");
        return rankPage(RankView.of(species, genus), order, family, genus, "", List.of(), journalPage, request, model);
    }

    /**
     * The page of {@code subject}, with what is known of the ranks it sits in: the subject's own record stands at its own
     * rank, and a rank that could not be read is null, which shortens the breadcrumb.
     */
    private String rankPage(RankView subject, @Nullable VertebrateOrder order, @Nullable VertebrateFamily family,
                            @Nullable VertebrateGenus genus, String childrenTitle, List<RankView> children,
                            Integer journalPage, HttpServletRequest request, Model model) {
        List<RankView> ancestors = Stream.of(
                order == null ? null : RankView.of(order),
                family == null ? null : RankView.of(family),
                genus == null ? null : RankView.of(genus))
                .filter(rank -> rank != null && !rank.name().equals(subject.name()))
                .toList();
        VertebrateFacts facts = factsOf(subject, order, ancestors);
        VertebrateGroup group = order == null ? null : order.group();
        CladeName placedIn = family != null && family.placedIn() != null
                ? family.placedIn()
                : order == null ? null : order.placedIn();

        model.addAttribute("subject", subject);
        model.addAttribute("facts", FactsPanel.of(facts, ancestors));
        model.addAttribute("breadcrumb", breadcrumb(group, ancestors, subject));
        model.addAttribute("cladeTrail", placedIn == null ? VertebrateCladeTrail.none() : trailTo(placedIn));
        model.addAttribute("ancestorIntros", intros(group, ancestors));
        model.addAttribute("sources", sourcesOf(subject, facts, ancestors));
        model.addAttribute("childrenTitle", childrenTitle);
        model.addAttribute("children", children.stream()
                .sorted(Comparator.comparing(RankView::title, String.CASE_INSENSITIVE_ORDER))
                .toList());
        addPhotos(subject, children, request, model);
        addRedescribe(subject, request, model);
        // a sighting is of a kind of animal: only a species page offers to start one
        model.addAttribute("observable", subject.name() instanceof VertebrateSpeciesName);
        addYourJournal(subject, journalPage, request, model);
        addDescription(model, subject.description());
        return "vertebrates/rank";
    }

    /**
     * The photos of the page's own rank, those the viewer may move to the organism they really show, which get the "Wrong
     * organism?" link, and for each card the photos of its rank and every rank under it.
     */
    private void addPhotos(RankView subject, List<RankView> children, HttpServletRequest request, Model model) {
        MethodObserver methodObserver = observer.forMethod("addPhotos");
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> images =
                vertebrateQuery.images().forParentName(subject.name()).stream()
                        // a stored image that fails its invariants is counted to fix and left out; the rest still show
                        .filter(methodObserver.validState(Level.WARN, (s, image) -> s.namedEntity(image, "image")))
                        .toList();
        model.addAttribute("photos", images.stream().map(OrganismImage::photo).toList());
        model.addAttribute("movable", movableRankPhotos.among(images, isAdmin(request), currentNaturalist(request),
                ids -> vertebrateQuery.observations().findByNameSet(ids).stream()));
        if (children.isEmpty()) {
            return;
        }
        ImageGallery gallery = vertebrateQuery.images()
                .forRankHierarchies(children.stream().map(RankView::name).collect(Collectors.toSet()));
        model.addAttribute("childPhotos", children.stream()
                .collect(Collectors.toMap(RankView::name, child -> gallery.forEntity(child.name()).stream()
                        .filter(methodObserver.validState(Level.WARN, (s, image) -> s.namedEntity(image, "childImage")))
                        .map(OrganismImage::photo)
                        .toList())));
    }

    /**
     * Offers an admin the Redescribe button while the rank's description is still the placeholder. The notice a redescribe
     * leaves arrives as a flash attribute the template reads by name.
     */
    private static void addRedescribe(RankView subject, HttpServletRequest request, Model model) {
        model.addAttribute("canRedescribe", isAdmin(request) && subject.description().isPlaceholderText());
        model.addAttribute("redescribeAction", VertebratePages.redescribe(subject.name()));
    }

    private static boolean isAdmin(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(ADMIN_ATTRIBUTE));
    }

    /** The viewer as a naturalist, or null for a visitor and for an account that is not one. */
    private static @Nullable NaturalistName currentNaturalist(HttpServletRequest request) {
        return request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE) instanceof String signedIn && !signedIn.isBlank()
                ? NaturalistName.of(signedIn)
                : null;
    }

    /**
     * The page's private section, "Your journal (only you see this)": one page of the signed-in naturalist's own sightings
     * with exactly this rank as a participant, and the photos of them tagged with it. Signed out, nothing is read.
     */
    private void addYourJournal(RankView subject, Integer journalPage, HttpServletRequest request, Model model) {
        NaturalistName me = currentNaturalist(request);
        if (me == null) {
            return;
        }
        MethodObserver methodObserver = observer.forMethod("addYourJournal");
        methodObserver.state(s -> s
                .entityName(me, "naturalist"))
                .throwWhenInvalid();
        int asked = methodObserver.arguments(i -> i
                .atLeast(journalPage, 0, "journalPage")
                .atMost(journalPage, MAX_JOURNAL_PAGE, "journalPage"))
                .observe(Level.INFO)
                .isNotValid() ? 0 : journalPage;
        EntityRef rank = refOf(subject.name());
        PageRequest pageRequest = PageRequest.console(asked);
        Page<Sighting> rows = journalQuery.sightings().forNaturalistAndParticipant(me, rank, pageRequest);
        Page<Sighting> sightings = methodObserver.state(s -> s.valueObject(rows, "sightingPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(rows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "sighting"))))
                .otherwise(() -> Pages.empty(pageRequest));
        Set<SightingId> ids = sightings.content().stream().map(Sighting::id).collect(Collectors.toSet());
        List<SightingPhoto> photos = ids.isEmpty() ? List.of() : journalQuery.photos().forSightings(ids).stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "sightingPhoto")))
                .filter(photo -> photo.shows().contains(rank))
                .toList();
        model.addAttribute("yourJournal", new VertebrateJournalSection(sightings, photos, subject.url(), rank));
    }

    /** The record {@code name} asks for; empty, and counted, when the name is no slug, is not held, or is held but broken. */
    private static <N extends EntityName, E extends NamedEntity<N>, C extends BehavioralCollection<E>> Optional<E> known(
            String page, N name, EntityQuery<N, E, C> query) {
        MethodObserver methodObserver = observer.forMethod(page);
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        Optional<E> found = query.getByName(name);
        if (methodObserver.state(s -> s
                .isPresent(found, "rank"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        // the catalogue holds it, but the stored record is invalid: counted to fix, answered as not found
        return found.filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "storedRank")));
    }

    /**
     * A rank's parent, or null when the record it names is missing or fails its rules: our own data out of step, counted
     * to fix. The page still renders.
     */
    private static <E extends NamedEntity<?>> @Nullable E parent(Optional<E> found, String rank) {
        MethodObserver methodObserver = observer.forMethod("parent");
        if (methodObserver.state(s -> s
                .isPresent(found, rank))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return found
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, rank)))
                .orElse(null);
    }

    /**
     * Everything recorded of {@code subject}, over the ancestry the page has read; null when its order is not known, which
     * {@link #parent} counted, or when the answer is broken, counted here.
     */
    private @Nullable VertebrateFacts factsOf(RankView subject, @Nullable VertebrateOrder order,
                                              List<RankView> ancestors) {
        if (order == null) {
            return null;
        }
        List<VertebrateRankName> ranks = new ArrayList<>(ancestors.reversed().stream().map(RankView::name).toList());
        ranks.addFirst(subject.name());
        VertebrateFacts facts = vertebrateQuery.factsOf(order, ranks);
        return observer.state("factsOf", s -> s
                .readModel(facts, "facts"))
                .observe(Level.WARN)
                .isNotValid() ? null : facts;
    }

    private static List<BreadcrumbSegment> breadcrumb(@Nullable VertebrateGroup group, List<RankView> ancestors,
                                                      RankView subject) {
        List<BreadcrumbSegment> segments = new ArrayList<>();
        segments.add(switch (group) {
            case null -> new BreadcrumbSegment("Birds and reptiles", "/vertebrates", null);
            case BIRD -> new BreadcrumbSegment("Birds", "/birds", null);
            case REPTILE -> new BreadcrumbSegment("Reptiles", "/reptiles", null);
        });
        ancestors.forEach(rank -> segments.add(new BreadcrumbSegment(rank.scientific(), rank.url(), rank.rankLabel())));
        segments.add(new BreadcrumbSegment(subject.scientific(), null, subject.rankLabel()));
        return segments;
    }

    /** The published sources cited for {@code subject}, and for each rank above it that a shown fact comes from. */
    private List<SourceView> sourcesOf(RankView subject, @Nullable VertebrateFacts facts, List<RankView> ancestors) {
        MethodObserver methodObserver = observer.forMethod("sourcesOf");
        Set<VertebrateRankName> cited = new LinkedHashSet<>();
        cited.add(subject.name());
        if (facts != null) {
            Stream.of(facts.diet(), facts.activity(), facts.nesting(), facts.venom(), facts.birth())
                    .filter(fact -> fact != null)
                    .forEach(fact -> cited.add(fact.subject()));
        }
        List<CitationAssociation> associations = citationAssociationQuery
                .findBySubjects(cited.stream().map(VertebratesController::refOf).collect(Collectors.toSet())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "association")))
                .toList();
        if (associations.isEmpty()) {
            return List.of();
        }
        Map<CitationName, Citation> citations = citationQuery
                .findByNameSet(associations.stream().map(CitationAssociation::citationName).collect(Collectors.toSet()))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "citation")))
                .collect(Collectors.toMap(Citation::name, Function.identity()));
        Map<EntityRef, String> above = ancestors.stream()
                .collect(Collectors.toMap(rank -> refOf(rank.name()), RankView::inWords));
        return associations.stream()
                .filter(association -> citations.containsKey(association.citationName()))
                .map(association -> new SourceView(citations.get(association.citationName()), association.note(),
                        above.get(association.subject())))
                .sorted(Comparator.comparing((SourceView source) -> source.trueOf() != null)
                        .thenComparing(source -> source.citation().title(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static EntityRef refOf(VertebrateRankName name) {
        return new EntityRef(VERTEBRATES, (EntityName) name);
    }

    // ── Clades ───────────────────────────────────────────────────────────

    /**
     * A clade's page: its description, the orders and families placed in it, and its narrower clades. Vertebrata and the
     * clades within it are ours; any other redirects to the console that owns it.
     */
    @GetMapping("/vertebrates/clades/{slug}")
    String cladeDetail(@PathVariable CladeName slug, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("cladeDetail");
        if (methodObserver.arguments(i -> i
                .entityName(slug, "slug"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, slug);
        }
        Optional<CladeView> found = treeOfLifeQuery.getByName(slug);
        if (methodObserver.state(s -> s
                .isPresent(found, "clade"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notInCatalog(response, model, slug);
        }
        CladeView view = found.get();
        // a malformed view of a known clade cannot be shown: counted, answered as not found, our tree to fix
        if (methodObserver.state(s -> s
                .readModel(view, "cladeView"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notInCatalog(response, model, slug);
        }
        CladeStep clade = view.subject();
        if (clade.region() != CladeRegion.VERTEBRATE) {
            return "redirect:" + VertebrateCladeTree.pageUrl(clade);
        }
        List<VertebrateOrder> orders = Pages.stream(CLADE_PAGE_SIZE, vertebrateQuery.orders()::findPage)
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "order")))
                .filter(order -> slug.equals(order.placedIn()))
                .toList();
        Set<VertebrateOrderName> listed = orders.stream()
                .map(VertebrateOrder::name)
                .collect(Collectors.toSet());
        // a family whose order is already on the page is reached through it
        List<VertebrateFamily> families = Pages.stream(CLADE_PAGE_SIZE, vertebrateQuery.families()::findPage)
                .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "family")))
                .filter(family -> slug.equals(family.placedIn()) && !listed.contains(family.orderName()))
                .toList();
        model.addAttribute("clade", clade);
        model.addAttribute("orders", orders.stream().map(RankView::of).toList());
        model.addAttribute("families", families.stream().map(RankView::of).toList());
        model.addAttribute("childClades", view.children());
        model.addAttribute("cladeTrail", trailOf(view, slug));
        Description description = clade.description();
        // a clade page without its description renders the rest of the page: counted, our tree to fix
        if (!methodObserver.state(s -> s
                .valueObject(description, "description"))
                .observe(Level.WARN)
                .isNotValid()) {
            addDescription(model, description);
        }
        return "vertebrates/clade";
    }

    private static CladeName cladeOf(VertebrateGroup group) {
        return switch (group) {
            case BIRD -> AVES;
            case REPTILE -> REPTILIA;
        };
    }

    /** The tree-of-life row down to {@code name}; none, counted to fix, when the tree does not know it. */
    private VertebrateCladeTrail trailTo(CladeName name) {
        return outlineOf(name)
                .map(view -> trailOf(view, null))
                .orElseGet(VertebrateCladeTrail::none);
    }

    private Optional<CladeView> outlineOf(CladeName name) {
        Optional<CladeView> found = treeOfLifeQuery.outline(name);
        // a placement the tree does not know, or a malformed view of it, is our data to fix: the page renders without it
        return observer.state("outlineOf", s -> s
                .readModel(found.orElse(null), "cladeView"))
                .observe(Level.WARN)
                .isNotValid() ? Optional.empty() : found;
    }

    /** The row to {@code view}'s clade, all read off the view. The caller has checked {@code view}. */
    private static VertebrateCladeTrail trailOf(CladeView view, @Nullable CladeName current) {
        List<CladeStep> steps = new ArrayList<>(view.cladeAncestry());
        steps.add(view.subject());
        return new VertebrateCladeTrail(steps, view.lineage(), view.narrower(), current);
    }

    /** What the group is, then each rank above the page's subject, broadest first. */
    private List<AncestorIntro> intros(@Nullable VertebrateGroup group, List<RankView> ancestors) {
        List<AncestorIntro> intros = new ArrayList<>();
        if (group != null) {
            outlineOf(cladeOf(group))
                    .map(view -> view.subject())
                    .filter(observer.validState("intros", Level.WARN, (s, clade) -> s
                            .valueObject(clade.description(), "groupDescription")))
                    .ifPresent(clade -> intros.add(intro(clade.displayName(), "intro-class-open", clade.description())));
        }
        ancestors.forEach(rank -> intros.add(intro(rank.rankLabel() + " " + rank.scientific(),
                "intro-" + rank.rankLabel().toLowerCase(Locale.ROOT) + "-open", rank.description())));
        return intros;
    }

    private AncestorIntro intro(String label, String storageKey, Description description) {
        return new AncestorIntro(label, storageKey,
                descriptionRenderer.render(description.preschool()),
                descriptionRenderer.render(description.elementary()),
                descriptionRenderer.render(description.secondary()),
                descriptionRenderer.render(description.university()));
    }

    /** Renders the four description levels under the attribute names {@code components/description.jte} expects. */
    private void addDescription(Model model, Description description) {
        model.addAttribute("descriptionPreschool", descriptionRenderer.render(description.preschool()));
        model.addAttribute("descriptionElementary", descriptionRenderer.render(description.elementary()));
        model.addAttribute("descriptionSecondary", descriptionRenderer.render(description.secondary()));
        model.addAttribute("descriptionUniversity", descriptionRenderer.render(description.university()));
    }

    /** Answers a name the catalogue does not hold with the not-found page and a 404. The caller has counted why. */
    private static String notInCatalog(HttpServletResponse response, Model model, EntityName name) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("name", name == null ? "" : NamedValues.value(name));
        return "vertebrates/not-found";
    }
}
