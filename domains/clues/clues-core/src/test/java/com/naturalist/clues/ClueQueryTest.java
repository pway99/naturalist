package com.naturalist.clues;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.GraphFocus;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.catalog.OrganismPages;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.catalog.InsectsOrganismPages;
import com.naturalist.insects.catalog.InsectsRelations;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Timeout;
import com.naturalist.taxonomy.ScientificName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The clues over the organism domains' own catalogue and EOL's sample records, under the N+1 select gate. */
class ClueQueryTest {

    private static final Observer observer = Observer.forClass(ClueQueryTest.class);

    private static final String SWALLOWTAIL = "insects/battus-philenor";
    private static final String HONEY_BEE = "insects/apis-mellifera";

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private Clues around(String focus) {
        Clues clues = nte.get(ClueQuery.class).around(GraphFocus.of(focus));
        assertThat(observer.forMethod("around").observable(clues, "clues").violations())
                .extracting(Constraint::name).isEmpty();
        return clues;
    }

    private Clues around(String focus, Map<String, Timeout> timeouts) {
        nte.context(CluesTestContextInternal.class).fake(Resilience.class, new TimeoutsResilience(timeouts));
        return around(focus);
    }

    private static List<String> names(Clues clues) {
        return clues.clues().stream().map(clue -> NamedValues.value(clue.answer().scientificName())).toList();
    }

    @Test
    void swallowtail_threeSourcedClues() {
        Clues clues = around(SWALLOWTAIL);

        assertThat(clues.focus()).isEqualTo(GraphFocus.of(SWALLOWTAIL));
        assertThat(clues.complete()).isTrue();
        assertThat(clues.clues()).extracting(Clue::kind)
                .containsExactly(ClueKind.EATEN_BY, ClueKind.FLOWERS, ClueKind.YOUNG_ON);
        // the radish and the California pipevine are recorded with it too, and the web already links both
        assertThat(names(clues)).containsExactly("Argiope aurantia", "Helianthus annuus", "Aristolochia erecta");
        assertThat(clues.clues()).allSatisfy(clue -> {
            assertThat(clue.answer().records()).isEqualTo(1);
            assertThat(clue.answer().says()).isEqualTo(ClueWords.says(clue.kind()));
        });

        Clue spider = clues.clues().getFirst();
        assertThat(spider.prompt()).isEqualTo(ClueWords.prompt(ClueKind.EATEN_BY, OrganismGroup.ARACHNID));
        assertThat(spider.answer().ref()).isNotNull();
        assertThat(spider.answer().ref().domain().value()).isEqualTo("arachnids");
        assertThat(spider.answer().focusable()).isFalse();
        assertThat(spider.answer().invitation()).isNull();
        assertThat(spider.answer().credit()).isEqualTo(new ClueCredit("iNaturalist observation 123310333",
                WebAddress.of("https://www.inaturalist.org/observations/123310333"),
                "Global Biotic Interactions (Poelen et al., 2014)",
                WebAddress.of("https://doi.org/10.1016/j.ecoinf.2014.08.005"),
                WebAddress.of("https://eol.org/records/R20-PK130045329")));

        ClueCredit hosts = clues.clues().getLast().answer().credit();
        assertThat(hosts.original()).startsWith("Gaden S. Robinson; Phillip R. Ackery");
        assertThat(hosts.originalLink()).isEqualTo(WebAddress.of("https://doi.org/10.5519/qd.bsucrxdz"));
    }

    @Test
    void honeyBee_hasClues() {
        Clues clues = around(HONEY_BEE);

        assertThat(clues.complete()).isTrue();
        assertThat(clues.clues()).extracting(Clue::kind)
                .containsExactly(ClueKind.EATEN_BY, ClueKind.FLOWERS, ClueKind.EATEN_BY);
        // equal counts: the western fence lizard's page comes before the bold jumping spider's
        assertThat(names(clues)).containsExactly("Sceloporus occidentalis", "Trifolium repens", "Phidippus audax");
        assertThat(clues.clues()).extracting(clue -> clue.answer().focusable()).containsExactly(false, true, false);
    }

    @Test
    void aPlant_isAskedWhoVisitsIt() {
        Clues clues = around("plants/trifolium-repens");

        assertThat(clues.clues()).extracting(Clue::kind).containsExactly(ClueKind.VISITORS);
        assertThat(names(clues)).containsExactly("Apis mellifera");
        assertThat(clues.clues().getFirst().answer().focusable()).isTrue();
    }

    @Test
    void uncataloguedAnswer_isAnInvitation() {
        ClueAnswer sunflower = around(SWALLOWTAIL).clues().get(1).answer();

        assertThat(sunflower.ref()).isNull();
        assertThat(sunflower.focusable()).isFalse();
        assertThat(sunflower.label()).isEqualTo(DisplayName.of("Helianthus annuus"));
        assertThat(sunflower.scientificName()).isEqualTo(ScientificName.of("Helianthus annuus"));
        assertThat(sunflower.invitation()).isEqualTo(ClueWords.invitation());
    }

    /** The rank is the entry's typed name's, however its scientific name is written. */
    @Test
    void aHigherRank_isNotFocusable() {
        CataloguedOrganism genus = new CataloguedOrganism(new EntityRef(new PlantsDomain(), PlantGenusName.of("trifolium")),
                EolPageId.of("703436"), OrganismGroup.PLANT, DisplayName.of("Clovers"),
                ScientificName.of("Trifolium sect. Trifolium"));
        ClueQuery query = new ClueQueryImpl(List.of(nte.get(InsectsOrganismPages.class), new OnePage(genus)),
                new RelationshipGraph(List.of(), Resilience.noOp()), nte.get(EolTraitQuery.class),
                nte.get(EolHierarchyQuery.class), Resilience.noOp());

        assertThat(query.around(GraphFocus.of(HONEY_BEE)).clues()).filteredOn(clue -> clue.kind() == ClueKind.FLOWERS)
                .singleElement().satisfies(clue -> {
            assertThat(clue.answer().ref()).isEqualTo(genus.ref());
            assertThat(clue.answer().focusable()).isFalse();
        });
    }

    private record OnePage(CataloguedOrganism organism) implements OrganismPages {
        @Override
        public DomainId domain() {
            return organism.ref().domain();
        }

        @Override
        public Optional<CataloguedOrganism> species(String slug) {
            return Optional.empty();
        }

        @Override
        public Map<EolPageId, CataloguedOrganism> onPages(Set<EolPageId> pages) {
            return pages.contains(organism.page()) ? Map.of(organism.page(), organism) : Map.of();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {SWALLOWTAIL, HONEY_BEE, "plants/trifolium-repens"})
    void noPromptTellsTheAnswersName(String focus) {
        assertThat(around(focus).clues()).isNotEmpty().allSatisfy(clue ->
                assertThat(Stream.of(clue.prompt().preschool(), clue.prompt().elementary(), clue.prompt().secondary(),
                        clue.prompt().university())
                        .map(text -> text.toLowerCase(Locale.ROOT)))
                        .noneMatch(text -> text.contains(NamedValues.value(clue.answer().label()).toLowerCase(Locale.ROOT)))
                        .noneMatch(text -> text.contains(NamedValues.value(clue.answer().scientificName()).toLowerCase(Locale.ROOT))));
    }

    @Test
    void compound_hasNone_complete() {
        assertThat(around("chemistry/aristolochic-acid"))
                .isEqualTo(new Clues(GraphFocus.of("chemistry/aristolochic-acid"), List.of(), true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"insects/no-such-insect", "nowhere/apis-mellifera", "insects/battus"})
    void unknownSlug_hasNone_complete(String focus) {
        assertThat(around(focus)).isEqualTo(new Clues(GraphFocus.of(focus), List.of(), true));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "insects", "insects/", "insects/<script>"})
    void malformedFocus_isRefusedAndCounted(String focus) {
        ClueQuery query = nte.get(ClueQuery.class);

        assertThatThrownBy(() -> query.around(GraphFocus.of(focus))).isInstanceOf(InvariantViolationException.class);
        assertThat(nte.counts().violationsUnder("ClueQueryImpl.around")).isNotEmpty();
    }

    @Test
    void recordsFail_noneAndNotComplete() {
        Clues clues = around(SWALLOWTAIL, Map.of(ClueQueryImpl.STRATEGY, TimeoutsResilience.failing()));

        assertThat(clues).isEqualTo(new Clues(GraphFocus.of(SWALLOWTAIL), List.of(), false));
        assertThat(nte.counts().checks("ClueQueryImpl.around.lookup"))
                .anyMatch(count -> "swallowed".equals(count.handling()));
    }

    /** A link that could not be read might be a clue's answer, so the clues are not chosen without it. */
    @Test
    void linksFail_noneAndNotComplete() {
        Clues clues = around(SWALLOWTAIL, Map.of(RelationshipGraph.GRAPH_FANOUT, TimeoutsResilience.failing()));

        assertThat(clues).isEqualTo(new Clues(GraphFocus.of(SWALLOWTAIL), List.of(), false));
        assertThat(nte.counts().violations("ClueQueryImpl.linkedWith.linksComplete")).hasSize(1);
    }

    @Test
    void tooSlow_noneAndNotComplete() {
        Clues clues = around(SWALLOWTAIL, Map.of(
                ClueQueryImpl.STRATEGY, TimeoutsResilience.real(Duration.ofMillis(200)),
                RelationshipGraph.GRAPH_FANOUT, TimeoutsResilience.slow(Duration.ofSeconds(30))));

        assertThat(clues).isEqualTo(new Clues(GraphFocus.of(SWALLOWTAIL), List.of(), false));
    }

    /** What a timeout gives up on still runs and may hold a connection, so its permit comes back only when it ends. */
    @Test
    void aTimedOutLookup_keepsItsPermitUntilItEnds() throws InterruptedException {
        CountDownLatch reading = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        TimeoutsResilience.Permits permits = new TimeoutsResilience.Permits(1);
        nte.context(CluesTestContextInternal.class).fake(Resilience.class, abandonedWhileReading(reading, released, permits));

        assertThat(around(SWALLOWTAIL)).isEqualTo(new Clues(GraphFocus.of(SWALLOWTAIL), List.of(), false));

        assertThat(permits.free()).isZero();
        released.countDown();
        assertThat(permits.comeBack()).isTrue();
    }

    /** Nobody is left to read the answer, so an abandoned lookup ends at the read it was given up in. */
    @Test
    void aTimedOutLookup_startsNoFurtherRead() throws InterruptedException {
        CountDownLatch reading = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        TimeoutsResilience.Permits permits = new TimeoutsResilience.Permits(1);
        Resilience resilience = abandonedWhileReading(reading, released, permits);
        nte.context(CluesTestContextInternal.class).fake(Resilience.class, resilience);
        CountedHierarchy hierarchy = new CountedHierarchy(nte.get(EolHierarchyQuery.class), new AtomicInteger());
        ClueQuery query = new ClueQueryImpl(List.of(nte.get(InsectsOrganismPages.class)),
                new RelationshipGraph(List.of(nte.get(InsectsRelations.class)), resilience),
                nte.get(EolTraitQuery.class), hierarchy, resilience);

        assertThat(query.around(GraphFocus.of(SWALLOWTAIL)).complete()).isFalse();
        released.countDown();

        assertThat(permits.comeBack()).isTrue();
        assertThat(hierarchy.reads()).hasValue(0);
    }

    /** Given up while it finds the entry, before it knows the page: the heaviest read, the partners, never starts. */
    @Test
    void aLookupGivenUpWhileFindingTheEntry_readsNoRecords() throws InterruptedException {
        CountDownLatch reading = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        TimeoutsResilience.Permits permits = new TimeoutsResilience.Permits(1);
        Resilience resilience = new TimeoutsResilience(
                Map.of(ClueQueryImpl.STRATEGY, TimeoutsResilience.abandoning(reading)),
                Map.of(ClueQueryImpl.STRATEGY, permits));
        nte.context(CluesTestContextInternal.class).fake(Resilience.class, resilience);
        CountedTraits traits = new CountedTraits(nte.get(EolTraitQuery.class), new AtomicInteger());
        ClueQuery query = new ClueQueryImpl(
                List.of(new HeldPages(nte.get(InsectsOrganismPages.class), TimeoutsResilience.held(reading, released))),
                new RelationshipGraph(List.of(nte.get(InsectsRelations.class)), resilience),
                traits, nte.get(EolHierarchyQuery.class), resilience);

        assertThat(query.around(GraphFocus.of(SWALLOWTAIL)).complete()).isFalse();
        released.countDown();

        assertThat(permits.comeBack()).isTrue();
        assertThat(traits.reads()).hasValue(0);
    }

    @Test
    void aFullBulkhead_noneAndNotComplete() {
        nte.context(CluesTestContextInternal.class).fake(Resilience.class, new TimeoutsResilience(Map.of(),
                Map.of(ClueQueryImpl.STRATEGY, new TimeoutsResilience.Permits(0))));

        assertThat(around(SWALLOWTAIL)).isEqualTo(new Clues(GraphFocus.of(SWALLOWTAIL), List.of(), false));
        assertThat(nte.counts().checks("ClueQueryImpl.around.lookup"))
                .anyMatch(count -> "swallowed".equals(count.handling()));
    }

    /** The lookup is given up while it reads the web's links, and that read goes on until it is released. */
    private static Resilience abandonedWhileReading(CountDownLatch reading, CountDownLatch released,
                                                    TimeoutsResilience.Permits permits) {
        return new TimeoutsResilience(
                Map.of(ClueQueryImpl.STRATEGY, TimeoutsResilience.abandoning(reading),
                        RelationshipGraph.GRAPH_FANOUT, TimeoutsResilience.held(reading, released)),
                Map.of(ClueQueryImpl.STRATEGY, permits));
    }

    /** Finds an entry only once it is let go. */
    private record HeldPages(OrganismPages pages, Timeout held) implements OrganismPages {
        @Override
        public DomainId domain() {
            return pages.domain();
        }

        @Override
        public Optional<CataloguedOrganism> species(String slug) {
            return held.execute(() -> pages.species(slug));
        }

        @Override
        public Map<EolPageId, CataloguedOrganism> onPages(Set<EolPageId> asked) {
            return pages.onPages(asked);
        }
    }

    private record CountedTraits(EolTraitQuery query, AtomicInteger reads) implements EolTraitQuery {
        @Override
        public PageTraitsQuery pageTraits() {
            return query.pageTraits();
        }

        @Override
        public TraitQuery traits() {
            reads.incrementAndGet();
            return query.traits();
        }

        @Override
        public TermQuery terms() {
            return query.terms();
        }

        @Override
        public ResourceQuery resources() {
            return query.resources();
        }

        @Override
        public ReleaseQuery releases() {
            return query.releases();
        }
    }

    private record CountedHierarchy(EolHierarchyQuery hierarchy, AtomicInteger reads) implements EolHierarchyQuery {
        @Override
        public TaxonQuery taxa() {
            reads.incrementAndGet();
            return hierarchy.taxa();
        }

        @Override
        public SynonymQuery synonyms() {
            return hierarchy.synonyms();
        }

        @Override
        public ReleaseQuery releases() {
            return hierarchy.releases();
        }

        @Override
        public ReleaseStatusQuery releaseStatus() {
            return hierarchy.releaseStatus();
        }
    }
}
