package com.naturalist.library;

import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyChanged;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.clades.Clade;
import com.naturalist.clades.CladeCommand;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeName;
import com.naturalist.clades.CladeQuery;
import com.naturalist.clades.CladesChanged;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * The tree of life as the consoles read it: the clades of the seed overlaid on EOL's lineages from the in-memory
 * EOL slice (Dynamic Hierarchy 3.2). The snapshot reads the clades and the lineages once each per build, and a clade's
 * page reads its references once; the N+1 gate of {@link NaturalistTestExtension} fails a test that reads any of them
 * per clade. The snapshot tests build their own tree over the graph's queries, with one method stood in for (a build
 * blocked, failed or counted on cue), and their own synchronous {@link DomainEvents}.
 */
class TreeOfLifeQueryImplTest {

    private static final Observer observer = Observer.forClass(TreeOfLifeQueryImplTest.class);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    TreeOfLifeQuery query;

    @Wired
    CladeCommand cladeCommand;

    @Wired
    CladeQuery cladeQuery;

    @Wired
    EolHierarchyQuery eolHierarchyQuery;

    @Wired
    CitationQuery citationQuery;

    // ----- trails -----

    @Test
    void ancestry_ofABookmark_followsEolsLineageWithTheBookmarksOverlaid() {
        List<CladeStep> trail = query.ancestry(CladeName.of("anthophila"));

        assertThat(shown(trail)).containsExactly(
                "EOL_NODE Life", "EOL_NODE Cellular Organisms", "BOOKMARK Eukaryota", "EOL_NODE Opisthokonta",
                "BOOKMARK Animalia", "EOL_NODE Bilateria", "EOL_NODE Protostomia", "EOL_NODE Ecdysozoa",
                "BOOKMARK Arthropoda", "EOL_NODE Pancrustacea", "EOL_NODE Hexapoda", "BOOKMARK Insecta",
                "EOL_NODE Pterygota", "EOL_NODE Neoptera", "BOOKMARK Holometabola", "EOL_NODE Hymenoptera",
                "EOL_NODE Apocrita", "EOL_NODE Aculeata", "BOOKMARK Apoidea", "BOOKMARK Anthophila");
    }

    @Test
    void ancestry_ofBirds_runsThroughTheReptilesAndTheDinosaurs() {
        List<CladeStep> bookmarks = query.ancestry(CladeName.of("aves")).stream()
                .filter(step -> step.kind() == CladeStep.Kind.BOOKMARK)
                .toList();

        assertThat(shown(bookmarks)).containsExactly("BOOKMARK Eukaryota", "BOOKMARK Animalia", "BOOKMARK Vertebrata",
                "BOOKMARK Reptilia", "BOOKMARK Dinosauria", "BOOKMARK Aves");
        assertThat(bookmarks).extracting(CladeStep::region).containsExactly(CladeRegion.ROOT, CladeRegion.ANIMAL,
                CladeRegion.VERTEBRATE, CladeRegion.VERTEBRATE, CladeRegion.VERTEBRATE, CladeRegion.VERTEBRATE);
    }

    @Test
    void ancestry_ofSnakes_runsThroughTheOrderTheyShareWithTheLizards() {
        List<CladeStep> trail = query.ancestry(CladeName.of("serpentes"));

        assertThat(shown(trail.subList(trail.size() - 2, trail.size())))
                .containsExactly("EOL_NODE Squamata", "BOOKMARK Serpentes");
        assertThat(trail.getLast().region()).isEqualTo(CladeRegion.VERTEBRATE);
    }

    @Test
    void ancestry_aBookmarkCarriesEolsNameForItsNode() {
        CladeStep holometabola = named(query.ancestry(CladeName.of("anthophila")), "holometabola");

        assertThat(holometabola.kind()).isEqualTo(CladeStep.Kind.BOOKMARK);
        assertThat(holometabola.displayName()).isEqualTo("Holometabola");
        assertThat(holometabola.eolName()).isEqualTo("Endopterygota");
        assertThat(holometabola.node()).isEqualTo(EolPageId.of("3016961"));
    }

    @Test
    void ancestry_aPlainEolNodeHasNoNameAndLinksByItsPage() {
        CladeStep hymenoptera = query.ancestry(CladeName.of("anthophila")).stream()
                .filter(step -> step.displayName().equals("Hymenoptera"))
                .findFirst()
                .orElseThrow();

        assertThat(hymenoptera.kind()).isEqualTo(CladeStep.Kind.EOL_NODE);
        assertThat(hymenoptera.name()).isNull();
        assertThat(hymenoptera.node()).isNotNull();
        assertThat(hymenoptera.rank()).contains(LinealRank.ORDER);
        assertThat(hymenoptera.references()).isEmpty();
    }

    @Test
    void ancestry_ofABetweenRungsClade_endsAfterItsUpperNode() {
        List<CladeStep> trail = query.ancestry(CladeName.of("fabids"));

        assertThat(shown(trail.subList(trail.size() - 3, trail.size())))
                .containsExactly("BOOKMARK Superrosids", "BOOKMARK Rosids", "BETWEEN_RUNGS Fabids");
        CladeStep fabids = trail.getLast();
        assertThat(fabids.node()).isNull();
        assertThat(fabids.eolName()).isNull();
        assertThat(fabids.rank()).isEmpty();
        assertThat(query.getByName(CladeName.of("fabids")).orElseThrow().subject().references())
                .extracting(Citation::name)
                .containsExactly(CitationName.of("apg-iv-2016"));
    }

    @Test
    void lineage_runsFromTheRootCladeDownToTheSubject_rankedAndUnrankedAlike() {
        CladeView anthophila = query.outline(CladeName.of("anthophila")).orElseThrow();

        assertThat(shown(anthophila.lineage())).containsExactly(
                "BOOKMARK Eukaryota", "EOL_NODE Opisthokonta", "BOOKMARK Animalia", "EOL_NODE Bilateria",
                "EOL_NODE Protostomia", "EOL_NODE Ecdysozoa", "BOOKMARK Arthropoda", "EOL_NODE Pancrustacea",
                "EOL_NODE Hexapoda", "BOOKMARK Insecta", "EOL_NODE Pterygota", "EOL_NODE Neoptera",
                "BOOKMARK Holometabola", "EOL_NODE Hymenoptera", "EOL_NODE Apocrita", "EOL_NODE Aculeata",
                "BOOKMARK Apoidea", "BOOKMARK Anthophila");
    }

    @Test
    void lineage_leavesOutBetweenRungsClades_whichAreNotOnEolsTree() {
        CladeView sophophora = query.outline(CladeName.of("sophophora")).orElseThrow();
        List<CladeStep> lineage = sophophora.lineage();

        assertThat(shown(lineage.subList(lineage.size() - 2, lineage.size())))
                .containsExactly("EOL_NODE Drosophilidae", "EOL_NODE Drosophila");
        assertThat(lineage).noneMatch(step -> step.kind() == CladeStep.Kind.BETWEEN_RUNGS);
    }

    @Test
    void ancestry_isStructureOnly_carryingNoReferences() {
        assertThat(query.ancestry(CladeName.of("fabids")))
                .allSatisfy(step -> assertThat(step.references()).isEmpty());
    }

    @Test
    void ancestry_betweenRungsCladesNestInsideEachOther() {
        List<CladeStep> trail = query.ancestry(CladeName.of("sophophora"));

        assertThat(shown(trail.subList(trail.size() - 4, trail.size()))).containsExactly(
                "EOL_NODE Drosophilidae", "BETWEEN_RUNGS Drosophilinae", "EOL_NODE Drosophila",
                "BETWEEN_RUNGS Sophophora");
    }

    @Test
    void ancestry_bookmarksWithoutReferencesCarryNone() {
        assertThat(named(query.ancestry(CladeName.of("anthophila")), "apoidea").references()).isEmpty();
    }

    @Test
    void ancestry_stepsCarryNoDescription() {
        assertThat(query.ancestry(CladeName.of("anthophila")))
                .allSatisfy(step -> assertThat(step.description()).isNull());
    }

    @Test
    void ancestry_unknownName_isEmpty() {
        assertThat(query.ancestry(CladeName.of("unobtainium"))).isEmpty();
    }

    @Test
    void ancestry_rejectsNull() {
        assertThatThrownBy(() -> query.ancestry(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    // ----- regions and ranks -----

    @Test
    void region_followsTheLineage() {
        List<CladeStep> trail = query.ancestry(CladeName.of("arachnida"));

        assertThat(named(trail, "eukaryota").region()).isEqualTo(CladeRegion.ROOT);
        assertThat(named(trail, "animalia").region()).isEqualTo(CladeRegion.ANIMAL);
        assertThat(named(trail, "arthropoda").region()).isEqualTo(CladeRegion.ANIMAL);
        assertThat(trail.getLast().region()).isEqualTo(CladeRegion.ARACHNID);
        assertThat(trail.getFirst().region()).isEqualTo(CladeRegion.ROOT);
    }

    @Test
    void region_ofAPlantCladeIsPlant_andABetweenRungsCladeTakesItsUppers() {
        List<CladeStep> trail = query.ancestry(CladeName.of("fabids"));

        assertThat(named(trail, "plantae").region()).isEqualTo(CladeRegion.PLANT);
        assertThat(trail.getLast().region()).isEqualTo(CladeRegion.PLANT);
    }

    @Test
    void rank_isEolsWhereALinnaeanRankMatches() {
        List<CladeStep> trail = query.ancestry(CladeName.of("lepidoptera"));

        assertThat(named(trail, "arthropoda").rank()).contains(LinealRank.PHYLUM);
        assertThat(named(trail, "insecta").rank()).contains(LinealRank.CLASS);
        assertThat(trail.getLast().rank()).contains(LinealRank.ORDER);
        assertThat(named(trail, "eukaryota").rank()).isEmpty();
        assertThat(named(trail, "holometabola").rank()).isEmpty();
    }

    // ----- a clade's page -----

    @Test
    void getByName_theSubjectIsTheLastStepOfItsTrail_withItsDescription() {
        CladeView view = query.getByName(CladeName.of("anthophila")).orElseThrow();

        assertThat(view.subject().name()).isEqualTo(CladeName.of("anthophila"));
        assertThat(view.subject().description()).isNotNull();
        assertThat(view.ancestry().getLast().name()).isEqualTo(CladeName.of("apoidea"));
        assertThat(view.ancestry()).allSatisfy(step -> assertThat(step.description()).isNull());
    }

    @Test
    void getByName_childrenAreTheCladesWhoseParentItIs_byDisplayName() {
        CladeView insecta = query.getByName(CladeName.of("insecta")).orElseThrow();

        assertThat(names(insecta.children())).containsExactly("blattodea", "hemiptera", "holometabola");
        assertThat(insecta.children()).allSatisfy(child -> assertThat(child.description()).isNotNull());
    }

    @Test
    void getByName_aBetweenRungsCladeIsAChildOfItsUpperBookmark() {
        CladeView rosids = query.getByName(CladeName.of("rosids")).orElseThrow();

        assertThat(names(rosids.children())).containsExactly("fabids", "malvids");
        assertThat(rosids.children()).allSatisfy(child -> {
            assertThat(child.kind()).isEqualTo(CladeStep.Kind.BETWEEN_RUNGS);
            assertThat(child.references()).extracting(Citation::name).containsExactly(CitationName.of("apg-iv-2016"));
        });
    }

    @Test
    void getByName_nestedBetweenRungsClades() {
        CladeView drosophilinae = query.getByName(CladeName.of("drosophilinae")).orElseThrow();

        assertThat(names(drosophilinae.children())).containsExactly("drosophila-sensu-stricto", "sophophora");
        assertThat(named(drosophilinae.ancestry(), "holometabola")).isNotNull();
    }

    @Test
    void getByName_narrowerHoldsTheChildCladesOfEveryNamedTrailClade() {
        CladeView view = query.getByName(CladeName.of("lepidoptera")).orElseThrow();

        assertThat(view.narrower().keySet()).extracting(NamedValues::value).containsExactlyInAnyOrder(
                "eukaryota", "animalia", "arthropoda", "insecta", "holometabola", "lepidoptera");
        assertThat(view.narrower().get(CladeName.of("lepidoptera"))).isEqualTo(view.children());
        assertThat(names(view.narrower().get(CladeName.of("eukaryota")))).containsExactly("animalia", "plantae");
        assertThat(view.narrower().values()).allSatisfy(children ->
                assertThat(children).allSatisfy(child -> assertThat(child.description()).isNotNull()));
    }

    @Test
    void getByName_theRootHasOnlyPlainEolNodesAbove() {
        CladeView eukaryota = query.getByName(CladeName.of("eukaryota")).orElseThrow();

        assertThat(eukaryota.ancestry()).allSatisfy(step ->
                assertThat(step.kind()).isEqualTo(CladeStep.Kind.EOL_NODE));
        assertThat(eukaryota.subject().region()).isEqualTo(CladeRegion.ROOT);
    }

    @Test
    void getByName_builtViewsHaveNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("getByName_builtViewsHaveNoInvariantViolations");
        for (String name : List.of("troidini", "sophophora", "anthophila", "eukaryota", "commelinids")) {
            CladeView view = query.getByName(CladeName.of(name)).orElseThrow();

            assertThat(methodObserver.observable(view, "view").violations()).as(name).isEmpty();
        }
    }

    @Test
    void getByName_unknownName_isEmpty() {
        assertThat(query.getByName(CladeName.of("unobtainium"))).isEmpty();
    }

    @Test
    void getByName_rejectsNull() {
        assertThatThrownBy(() -> query.getByName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void getByName_rejectsAMalformedName() {
        assertThatThrownBy(() -> query.getByName(CladeName.of("Not A Slug")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    // ----- an EOL node's own view -----

    @Test
    void outlineOf_aPlainNode_isTheTrailThroughItsLineage_withItLast() {
        CladeStep hymenoptera = query.ancestry(CladeName.of("anthophila")).stream()
                .filter(step -> step.displayName().equals("Hymenoptera"))
                .findFirst()
                .orElseThrow();
        EolLineage lineage = eolHierarchyQuery.taxa().lineages(Set.of(hymenoptera.node())).get(hymenoptera.node());

        CladeView view = query.outlineOf(lineage);

        assertThat(view.subject()).isEqualTo(hymenoptera);
        assertThat(shown(view.cladeAncestry())).containsExactly(
                "BOOKMARK Eukaryota", "BOOKMARK Animalia", "BOOKMARK Arthropoda", "BOOKMARK Insecta",
                "BOOKMARK Holometabola");
        assertThat(view.children()).isEmpty();
        assertThat(view.narrower().keySet()).extracting(NamedValues::value).containsExactlyInAnyOrder(
                "eukaryota", "animalia", "arthropoda", "insecta", "holometabola");
        MethodObserver methodObserver = observer.forMethod("outlineOf_aPlainNode_isTheTrailThroughItsLineage_withItLast");
        assertThat(methodObserver.observable(view, "view").violations()).isEmpty();
    }

    @Test
    void outlineOf_aBookmarkedNode_hasTheCladesOwnTrailAndNarrowerClades() {
        CladeView clade = query.outline(CladeName.of("lepidoptera")).orElseThrow();
        EolLineage lineage = eolHierarchyQuery.taxa().lineages(Set.of(clade.subject().node()))
                .get(clade.subject().node());

        CladeView view = query.outlineOf(lineage);

        assertThat(view.subject().name()).isEqualTo(clade.subject().name());
        assertThat(view.ancestry()).isEqualTo(clade.ancestry());
        assertThat(view.children()).isEqualTo(clade.children());
        assertThat(view.narrower()).isEqualTo(clade.narrower());
    }

    @Test
    void outlineOf_rejectsNull() {
        assertThatThrownBy(() -> query.outlineOf(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("lineage");
    }

    // ----- a clade EOL's tree lacks -----

    @Test
    void aBookmarkOnANodeEolLacks_standsAloneAndStaysOutOfTheTree() {
        cladeCommand.save(Clade.citing(CladeInfo.of(CladeName.of("lost-clade"), "Lost clade", description(),
                CladeInfo.OnEol.of(EolPageId.of("999999991"))), Set.of()));

        CladeView view = query.getByName(CladeName.of("lost-clade")).orElseThrow();
        assertThat(view.ancestry()).isEmpty();
        assertThat(view.children()).isEmpty();
        assertThat(view.subject().region()).isEqualTo(CladeRegion.ROOT);
        assertThat(view.subject().eolName()).isNull();
        assertThat(names(query.ancestry(CladeName.of("lost-clade")))).containsExactly("lost-clade");
        assertThat(query.tree().name()).isEqualTo(CladeName.of("eukaryota"));
    }

    // ----- the tree -----

    @Test
    void tree_isRootedAtEukaryota() {
        TreeOfLifeQuery.CladeTreeNode tree = query.tree();

        assertThat(tree.name()).isEqualTo(CladeName.of("eukaryota"));
        assertThat(tree.children().stream().map(node -> NamedValues.value(node.name())).toList())
                .containsExactly("animalia", "plantae");
        assertThat(tree.children().getFirst().rank()).contains(LinealRank.KINGDOM);
    }

    @Test
    void tree_holdsEveryCladeOnce() {
        List<String> all = new ArrayList<>();
        collect(query.tree(), all);

        assertThat(all).hasSize(37).doesNotHaveDuplicates().contains("fabids", "sophophora", "troidini");
    }

    @Test
    void tree_hasNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("tree_hasNoInvariantViolations");

        assertThat(methodObserver.observable(query.tree(), "tree").violations()).isEmpty();
    }

    // ----- the snapshot and its rebuilds -----

    @Test
    void emptyDatabase_answersEmptyTree() {
        CladeQuery noClades = overriding(CladeQuery.class, cladeQuery, "infos", args ->
                overriding(CladeQuery.InfoQuery.class, cladeQuery.infos(), "findPage", page ->
                        emptyPage((PageRequest) page[0])));
        TreeOfLifeQuery empty = new TreeOfLifeQueryImpl(noClades, eolHierarchyQuery, citationQuery, DomainEvents.immediate());

        assertThat(empty.tree().children()).isEmpty();
        assertThat(empty.getByName(CladeName.of("anthophila"))).isEmpty();
        assertThat(empty.ancestry(CladeName.of("anthophila"))).isEmpty();
    }

    @Test
    void save_thenRead_showsTheNewClade() {
        CladeName lost = CladeName.of("lost-clade");
        assertThat(query.getByName(lost)).isEmpty();

        cladeCommand.save(Clade.citing(CladeInfo.of(lost, "Lost clade", description(),
                CladeInfo.OnEol.of(EolPageId.of("999999991"))), Set.of()));

        assertThat(query.getByName(lost)).isPresent();
    }

    @Test
    void read_duringRebuild_answersFromOldSnapshot() throws InterruptedException {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean blockNext = new AtomicBoolean();
        DomainEvents events = DomainEvents.immediate();
        TreeOfLifeQuery tree = new TreeOfLifeQueryImpl(cladeQuery, lineagesThen(() -> {
            if (blockNext.compareAndSet(true, false)) {
                entered.countDown();
                await(release);
            }
        }), citationQuery, events);
        saveLostClade();
        blockNext.set(true);

        Thread publisher = Thread.ofPlatform().start(() -> events.publish(EolHierarchyChanged.of()));
        try {
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            Optional<CladeView> old = assertTimeoutPreemptively(Duration.ofMillis(200),
                    () -> tree.getByName(CladeName.of("anthophila")));
            assertThat(old).isPresent();
            assertThat(tree.getByName(CladeName.of("lost-clade"))).isEmpty();
        } finally {
            release.countDown();
            publisher.join(5000);
        }
        assertThat(tree.getByName(CladeName.of("lost-clade"))).isPresent();
    }

    @Test
    void rebuild_failing_keepsOldSnapshot() {
        AtomicBoolean failNext = new AtomicBoolean();
        DomainEvents events = DomainEvents.immediate();
        TreeOfLifeQuery tree = new TreeOfLifeQueryImpl(cladeQuery, lineagesThen(() -> {
            if (failNext.compareAndSet(true, false)) {
                throw new IllegalStateException("lineages failed");
            }
        }), citationQuery, events);
        saveLostClade();
        failNext.set(true);

        events.publish(EolHierarchyChanged.of());

        assertThat(tree.getByName(CladeName.of("anthophila"))).isPresent();
        assertThat(tree.getByName(CladeName.of("lost-clade"))).isEmpty();

        events.publish(EolHierarchyChanged.of());

        assertThat(tree.getByName(CladeName.of("lost-clade"))).isPresent();
    }

    @Test
    void firstBuild_failing_schedulesOneRetry_whichBuildsTheTree() {
        AtomicInteger builds = new AtomicInteger();
        AtomicBoolean failNext = new AtomicBoolean(true);
        TreeOfLifeQueryImpl tree = new TreeOfLifeQueryImpl(cladeQuery, lineagesThen(() -> {
            builds.incrementAndGet();
            if (failNext.compareAndSet(true, false)) {
                throw new IllegalStateException("database unreachable");
            }
        }), citationQuery, DomainEvents.immediate());

        assertThat(tree.tree().children()).isEmpty();
        assertThat(tree.retryPending()).isTrue();

        tree.retryFirstBuild();

        assertThat(tree.getByName(CladeName.of("anthophila"))).isPresent();
        assertThat(tree.retryPending()).isFalse();
        tree.retryFirstBuild();
        assertThat(builds.get()).as("once, not a loop").isEqualTo(2);
    }

    @Test
    void firstBuild_failing_thenAnEventRebuilds_cancelsTheRetry() {
        AtomicInteger builds = new AtomicInteger();
        AtomicBoolean failNext = new AtomicBoolean(true);
        DomainEvents events = DomainEvents.immediate();
        TreeOfLifeQueryImpl tree = new TreeOfLifeQueryImpl(cladeQuery, lineagesThen(() -> {
            builds.incrementAndGet();
            if (failNext.compareAndSet(true, false)) {
                throw new IllegalStateException("database unreachable");
            }
        }), citationQuery, events);

        events.publish(EolHierarchyChanged.of());

        assertThat(tree.getByName(CladeName.of("anthophila"))).isPresent();
        assertThat(tree.retryPending()).isFalse();
        tree.retryFirstBuild();
        assertThat(builds.get()).isEqualTo(2);
    }

    @Test
    void firstBuild_failingAgainOnItsRetry_keepsTheEmptyTree_andRetriesNoMore() {
        AtomicInteger builds = new AtomicInteger();
        TreeOfLifeQueryImpl tree = new TreeOfLifeQueryImpl(cladeQuery, lineagesThen(() -> {
            builds.incrementAndGet();
            throw new IllegalStateException("database unreachable");
        }), citationQuery, DomainEvents.immediate());

        tree.retryFirstBuild();

        assertThat(tree.tree().children()).isEmpty();
        assertThat(tree.retryPending()).isFalse();
        assertThat(builds.get()).isEqualTo(2);
    }

    @Test
    void firstBuild_succeeding_schedulesNoRetry() {
        TreeOfLifeQueryImpl tree = new TreeOfLifeQueryImpl(cladeQuery, eolHierarchyQuery, citationQuery,
                DomainEvents.immediate());

        assertThat(tree.retryPending()).isFalse();
    }

    @Test
    void burst_ofEvents_coalescesToAtMostTwoBuilds() throws InterruptedException {
        AtomicInteger builds = new AtomicInteger();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean blockNext = new AtomicBoolean();
        DomainEvents events = DomainEvents.immediate();
        new TreeOfLifeQueryImpl(cladeQuery, lineagesThen(() -> {
            builds.incrementAndGet();
            if (blockNext.compareAndSet(true, false)) {
                entered.countDown();
                await(release);
            }
        }), citationQuery, events);
        builds.set(0);
        blockNext.set(true);

        Thread publisher = Thread.ofPlatform().start(() -> events.publish(EolHierarchyChanged.of()));
        try {
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            for (int i = 1; i < 20; i++) {
                events.publish(CladesChanged.of(CladeName.of("anthophila")));
            }
        } finally {
            release.countDown();
            publisher.join(5000);
        }

        assertThat(builds.get()).isEqualTo(2);
    }

    @Test
    void getByName_readsReferencesOnce() {
        AtomicInteger reads = new AtomicInteger();
        CladeQuery counting = overriding(CladeQuery.class, cladeQuery, "references", args ->
                overriding(CladeQuery.ReferenceQuery.class, cladeQuery.references(), "forCladeNames", names -> {
                    reads.incrementAndGet();
                    return cladeQuery.references().forCladeNames(castNames(names[0]));
                }));
        TreeOfLifeQuery tree = new TreeOfLifeQueryImpl(counting, eolHierarchyQuery, citationQuery, DomainEvents.immediate());

        CladeView rosids = tree.getByName(CladeName.of("rosids")).orElseThrow();

        assertThat(rosids.children()).allSatisfy(child ->
                assertThat(child.references()).extracting(Citation::name)
                        .containsExactly(CitationName.of("apg-iv-2016")));
        assertThat(reads.get()).isEqualTo(1);
    }

    @Test
    void getByName_referencesCarryTheirCitationsTitle_readInOneCitationRead() {
        AtomicInteger reads = new AtomicInteger();
        CitationQuery counting = overriding(CitationQuery.class, citationQuery, "findByNameSet", names -> {
            reads.incrementAndGet();
            return citationQuery.findByNameSet(castCitations(names[0]));
        });
        TreeOfLifeQuery tree = new TreeOfLifeQueryImpl(cladeQuery, eolHierarchyQuery, counting,
                DomainEvents.immediate());

        CladeView rosids = tree.getByName(CladeName.of("rosids")).orElseThrow();

        assertThat(rosids.children()).allSatisfy(child -> {
            assertThat(child.references()).hasSize(1);
            Citation apgIv = child.references().getFirst();
            assertThat(apgIv.title()).isEqualTo("An update of the Angiosperm Phylogeny Group classification for the "
                    + "orders and families of flowering plants: APG IV");
            assertThat(NamedValues.value(apgIv.authorityReference().url())).isEqualTo("https://doi.org/10.1111/boj.12385");
        });
        assertThat(reads.get()).isEqualTo(1);
    }

    @Test
    void getByName_aReferenceToACitationLibraryLacks_isLeftOut() {
        CitationQuery noCitations = overriding(CitationQuery.class, citationQuery, "findByNameSet", names ->
                CitationCollection.empty());
        TreeOfLifeQuery tree = new TreeOfLifeQueryImpl(cladeQuery, eolHierarchyQuery, noCitations,
                DomainEvents.immediate());

        CladeView rosids = tree.getByName(CladeName.of("rosids")).orElseThrow();

        assertThat(names(rosids.children())).containsExactly("fabids", "malvids");
        assertThat(rosids.children()).allSatisfy(child -> assertThat(child.references()).isEmpty());
    }

    @Test
    void getByName_noReferencesShown_readsNoCitations() {
        AtomicInteger reads = new AtomicInteger();
        CitationQuery counting = overriding(CitationQuery.class, citationQuery, "findByNameSet", names -> {
            reads.incrementAndGet();
            return citationQuery.findByNameSet(castCitations(names[0]));
        });
        TreeOfLifeQuery tree = new TreeOfLifeQueryImpl(cladeQuery, eolHierarchyQuery, counting,
                DomainEvents.immediate());

        CladeView eukaryota = tree.getByName(CladeName.of("eukaryota")).orElseThrow();

        assertThat(eukaryota.narrower().values().stream().flatMap(List::stream))
                .allSatisfy(step -> assertThat(step.references()).isEmpty());
        assertThat(reads.get()).isZero();
    }

    @Test
    void outline_selectsNothing_andCarriesNoReferences() {
        AtomicInteger reads = new AtomicInteger();
        CladeQuery counting = overriding(CladeQuery.class, cladeQuery, "references", args -> {
            reads.incrementAndGet();
            return cladeQuery.references();
        });
        TreeOfLifeQuery tree = new TreeOfLifeQueryImpl(counting, eolHierarchyQuery, citationQuery, DomainEvents.immediate());

        CladeView rosids = tree.outline(CladeName.of("rosids")).orElseThrow();

        assertThat(names(rosids.children())).containsExactly("fabids", "malvids");
        assertThat(rosids.subject().description()).isNotNull();
        List<CladeStep> shown = new ArrayList<>(rosids.ancestry());
        shown.add(rosids.subject());
        rosids.narrower().values().forEach(shown::addAll);
        assertThat(shown).allSatisfy(step -> assertThat(step.references()).isEmpty());
        assertThat(reads.get()).isZero();
    }

    @Test
    void outline_unknownName_isEmpty() {
        assertThat(query.outline(CladeName.of("unobtainium"))).isEmpty();
    }

    @Test
    void outline_rejectsNull() {
        assertThatThrownBy(() -> query.outline(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    private void saveLostClade() {
        cladeCommand.save(Clade.citing(CladeInfo.of(CladeName.of("lost-clade"), "Lost clade", description(),
                CladeInfo.OnEol.of(EolPageId.of("999999991"))), Set.of()));
    }

    /** The graph's EOL query, whose {@code lineages} runs {@code before} first: a build blocked or failed on cue. */
    private EolHierarchyQuery lineagesThen(Runnable before) {
        EolHierarchyQuery.TaxonQuery taxa = eolHierarchyQuery.taxa();
        return overriding(EolHierarchyQuery.class, eolHierarchyQuery, "taxa", args ->
                overriding(EolHierarchyQuery.TaxonQuery.class, taxa, "lineages", anchors -> {
                    before.run();
                    Map<EolPageId, EolLineage> lineages = taxa.lineages(castAnchors(anchors[0]));
                    return lineages;
                }));
    }

    /** {@code target} with one method answered by {@code answer}: a delegating stand-in, not a whole fake. */
    private static <T> T overriding(Class<T> port, T target, String method, Function<Object[], Object> answer) {
        return port.cast(Proxy.newProxyInstance(port.getClassLoader(), new Class<?>[]{port}, (proxy, called, args) -> {
            if (called.getName().equals(method)) {
                return answer.apply(args);
            }
            try {
                return called.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
    }

    private static Page<CladeInfo> emptyPage(PageRequest request) {
        return new Page<>(List.of(), request.pageNumber(), request.pageSize(), 0, false);
    }

    @SuppressWarnings("unchecked")
    private static Set<CitationName> castCitations(Object names) {
        return (Set<CitationName>) names;
    }

    @SuppressWarnings("unchecked")
    private static Set<EolPageId> castAnchors(Object anchors) {
        return (Set<EolPageId>) anchors;
    }

    @SuppressWarnings("unchecked")
    private static Set<CladeName> castNames(Object names) {
        return (Set<CladeName>) names;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("the latch was never released");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void collect(TreeOfLifeQuery.CladeTreeNode node, List<String> into) {
        into.add(NamedValues.value(node.name()));
        node.children().forEach(child -> collect(child, into));
    }

    private static List<String> shown(List<CladeStep> steps) {
        return steps.stream().map(step -> step.kind() + " " + step.displayName()).toList();
    }

    private static List<String> names(List<CladeStep> steps) {
        return steps.stream().map(CladeStep::name).filter(Objects::nonNull).map(NamedValues::value).toList();
    }

    private static CladeStep named(List<CladeStep> steps, String name) {
        Optional<CladeStep> found = steps.stream().filter(step -> CladeName.of(name).equals(step.name())).findFirst();
        return found.orElseThrow(() -> new AssertionError("no step named " + name));
    }

    private static Description description() {
        return new Description("A preschool line.", "An elementary line.", "A secondary line.", "A university line.");
    }
}
