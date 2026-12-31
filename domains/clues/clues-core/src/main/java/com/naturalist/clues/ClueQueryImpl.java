package com.naturalist.clues;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.traits.EolAttribution;
import com.naturalist.authority.eol.traits.EolPartner;
import com.naturalist.authority.eol.traits.EolTrait;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.AttributionCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.EntityLinks;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.GraphFocus;
import com.naturalist.catalog.OrganismPages;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.data.SuppressRepeatedSelect;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;
import com.naturalist.resilience.Timeout;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.RankName;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.only;

/**
 * {@link ClueQuery} over EOL's interaction records and the organism domains' catalogues. Which records make clues is
 * {@link ClueSelection}'s, the words {@link ClueWords}' and the credit {@link ClueCredits}'.
 *
 * <h2>One time limit</h2>
 * The whole lookup runs under the strategy {@link #STRATEGY}, on the request path: clues are an extra to a page that is
 * whole without them, so a slow or failing database costs the reader no more than that, and is answered as not
 * {@link Clues#complete complete}.
 *
 * <h2>Few at once</h2>
 * A timeout answers the reader and does not stop the work, which still holds a pooled connection. So each lookup also
 * takes a permit, inside the timeout, and an abandoned one keeps it until its work ends: however many are given up on,
 * the graph and every other page still get a connection. An abandoned lookup starts no further step. A lookup that gets no
 * permit is answered as not complete too.
 *
 * <h2>Batched</h2>
 * The number of reads is the same however many organisms are recorded with the entry.
 */
@DomainService
@Resilient(name = ClueQueryImpl.STRATEGY)
public class ClueQueryImpl implements ClueQuery {

    /** The circuit breaker, the time limit and the permit around one lookup, in that order. */
    public static final String STRATEGY = "clues.lookup";

    private static final Observer observer = Observer.forClass(ClueQueryImpl.class);

    private final List<OrganismPages> organisms;
    private final RelationshipGraph graph;
    private final EolTraitQuery traits;
    private final EolHierarchyQuery hierarchy;
    private final Resilience resilience;

    public ClueQueryImpl(List<OrganismPages> organisms, RelationshipGraph graph, EolTraitQuery traits,
                         EolHierarchyQuery hierarchy, Resilience resilience) {
        this.organisms = List.copyOf(organisms);
        this.graph = graph;
        this.traits = traits;
        this.hierarchy = hierarchy;
        this.resilience = resilience;
    }

    @Override
    public Clues around(String focus) {
        MethodObserver methodObserver = observer.forMethod("around");
        methodObserver.arguments(i -> i
                .notNull(focus, "focus")
                .maxLength(focus, GraphFocus.MAX_LENGTH, "focus")
                .isTrue(focus, GraphFocus::wellFormed, "focusShape"))
                .throwWhenInvalid();
        Timeout timeout = resilience.timeout(STRATEGY);
        CircuitBreaker breaker = resilience.circuitBreaker(STRATEGY);
        Bulkhead bulkhead = resilience.bulkhead(STRATEGY);
        AtomicBoolean abandoned = new AtomicBoolean();
        try {
            // the permit is taken inside the timeout: what the timeout gives up on still runs, and keeps it until it ends
            return breaker.execute(() -> timeout.execute(() -> bulkhead.execute(() -> lookup(focus, abandoned))));
        } catch (RuntimeException e) {
            abandoned.set(true);
            methodObserver.noticeError("lookup", e, Handling.SWALLOWED);
            return new Clues(focus, List.of(), false);
        }
    }

    private Clues lookup(String focus, AtomicBoolean abandoned) {
        // most entries of the web are no organism with an EOL page (a compound, a family): expected, and no clues
        return organism(focus)
                .map(organism -> new Clues(focus, cluesOf(organism, abandoned), true))
                .orElseGet(() -> new Clues(focus, List.of(), true));
    }

    private Optional<CataloguedOrganism> organism(String focus) {
        String domain = StringUtils.substringBefore(focus, "/");
        String slug = StringUtils.substringAfter(focus, "/");
        return organisms.stream()
                .filter(pages -> pages.domain().value().equals(domain))
                .findFirst()
                .flatMap(pages -> pages.species(slug));
    }

    /**
     * The clues, or none once the lookup is {@code abandoned}: nobody reads the answer then, so no further step starts.
     */
    private List<Clue> cluesOf(CataloguedOrganism organism, AtomicBoolean abandoned) {
        observer.arguments("cluesOf", i -> i
                .valueObject(organism, "organism"))
                .throwWhenInvalid();
        if (abandoned.get()) return List.of();
        PartnerCollection partners = traits.traits().partners(ClueSelection.searchFor(organism.page()));
        if (abandoned.get()) return List.of();
        Map<EolPageId, CataloguedOrganism> catalogued = catalogued(partners);
        if (abandoned.get()) return List.of();
        Set<EntityRef> linked = linkedWith(organism.ref());
        if (abandoned.get()) return List.of();
        List<ClueCandidate> shortlist = ClueSelection.shortlist(organism, partners, catalogued, linked);
        Map<EolPageId, EolLineage> lineages = hierarchy.taxa().lineages(ClueSelection.pagesToName(shortlist));
        if (abandoned.get()) return List.of();
        return written(ClueSelection.choose(shortlist, lineages));
    }

    /** The catalogue entry on each partner's page, each domain asked once for all of them. */
    private Map<EolPageId, CataloguedOrganism> catalogued(PartnerCollection partners) {
        Set<EolPageId> pages = partners.stream().map(EolPartner::partner).collect(Collectors.toSet());
        Map<EolPageId, CataloguedOrganism> catalogued = new LinkedHashMap<>();
        for (OrganismPages domain : organisms) {
            domain.onPages(pages).forEach(catalogued::putIfAbsent);
        }
        return catalogued;
    }

    /** The entries the web links to {@code ref}. Without every domain's links a clue could tell what the web shows. */
    @SuppressRepeatedSelect(reason = "The graph and OrganismPages.onPages are two ports of the same organism core, and "
            + "each reads its species and genera by name once, for different names. Neither can hand its rows to the other "
            + "without one port knowing what the other needs. It is one more read of each, however many partners there are.")
    private Set<EntityRef> linkedWith(EntityRef ref) {
        EntityLinks links = graph.linksTouching(Set.of(ref));
        observer.state("linkedWith", s -> s
                .readModel(links, "links")
                .isTrue(links, EntityLinks::complete, "linksComplete"))
                .throwWhenInvalid();
        Set<EntityRef> linked = new HashSet<>();
        links.relations().stream().forEach(relation -> {
            linked.add(relation.from());
            linked.add(relation.to());
        });
        linked.remove(ref);
        return linked;
    }

    private List<Clue> written(List<ChosenClue> chosen) {
        if (chosen.isEmpty()) return List.of();
        Set<EolTraitName> credited = chosen.stream().map(clue -> clue.candidate().credited()).collect(Collectors.toSet());
        TraitCollection records = traits.traits().findByNameSet(credited);
        AttributionCollection attributions = traits.traits().attributions(records);
        Map<EolTraitName, EolTrait> byName = records.stream().collect(Collectors.toMap(EolTrait::name, trait -> trait));
        MethodObserver methodObserver = observer.forMethod("written");
        List<Clue> clues = new ArrayList<>();
        for (ChosenClue clue : chosen) {
            EolTrait record = byName.get(clue.candidate().credited());
            EolAttribution attribution = attributions.forTrait(clue.candidate().credited()).orElse(null);
            // a record without a source to name makes no clue: it is counted, and the other clues stand
            if (methodObserver.state(s -> s
                    .namedEntity(record, "record", only(EolTrait::name))
                    .readModel(attribution, "attribution", only(EolAttribution::resource, EolAttribution::resourceTitle,
                            EolAttribution::record, EolAttribution::references)))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            clues.add(clue(clue, ClueCredits.credit(record, attribution)));
        }
        return clues;
    }

    private static Clue clue(ChosenClue clue, ClueCredit credit) {
        ClueCandidate candidate = clue.candidate();
        CataloguedOrganism organism = candidate.organism();
        return new Clue(clue.kind(),
                ClueWords.prompt(clue.kind(), organism == null ? null : organism.group()),
                new ClueAnswer(organism == null ? null : organism.ref(), focusable(organism), clue.label(),
                        clue.scientificName(), ClueWords.says(clue.kind()), candidate.records(),
                        organism == null ? ClueWords.invitation() : null, credit));
    }

    /** Explore centres on the species of a domain whose entries the graph draws, and on no higher rank. */
    private static boolean focusable(@Nullable CataloguedOrganism organism) {
        return organism != null
                && organism.ref().domain().naturalKind() != null
                && organism.ref().name() instanceof RankName name
                && name.rank() == LinealRank.SPECIES;
    }
}
