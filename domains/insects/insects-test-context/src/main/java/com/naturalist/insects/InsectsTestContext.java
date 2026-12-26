package com.naturalist.insects;

import com.naturalist.test.context.TestGraph;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.RankPhotoKeeper;
import com.naturalist.insects.catalog.InsectsCatalogContribution;
import com.naturalist.insects.lifestage.InsectLifeStageQuery;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;

import java.time.Clock;

/**
 * Pre-wired, in-memory read and write surface for the insects bounded context, for other domains'
 * tests and external adapters. A facade over one {@link TestGraph} per {@code create} call: the wiring
 * lives once, in insects-core's {@link InsectsTestContextInternal} (and library's and life stage's
 * internal contexts) plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes. Each accessor returns what the graph builds, already traced.
 *
 * <p>An {@link ImageStore} passed to {@code create} replaces that type everywhere in the graph; every other
 * outside-world port is {@link InsectsTestContextInternal}'s default, which lives there alone.
 *
 * <p>Bulk test-data seeding still goes through the supplied {@link NaturalistDatabase} and the domain's
 * {@code *TestEntitySource} classes — the command surface exists for exercising the public write port
 * end-to-end, not for fixture loading.
 *
 * <p><b>Not a JUnit extension.</b> Consumers that need per-method reset wrap a
 * {@code NaturalistTestExtension} (from {@code framework-test}) alongside this context.
 */
public class InsectsTestContext {
    private static final Observer observer = Observer.forClass(InsectsTestContext.class);

    private final TestGraph graph;

    private InsectsTestContext(TestGraph graph) {
        this.graph = graph;
        // beside ecology's test context, two contexts on one classpath provide each of these ports
        InsectsTestContextInternal context = graph.context(InsectsTestContextInternal.class);
        context.fake(Clock.class, Clock.systemUTC());
        context.fake(DomainEvents.class, DomainEvents.immediate());
    }

    /** Every outside-world port is {@link InsectsTestContextInternal}'s default. */
    public static InsectsTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new InsectsTestContext(TestGraph.create(db));
    }

    /** Hands over {@code imageStore}; every other outside-world port is the internal context's default. */
    public static InsectsTestContext create(NaturalistDatabase db, ImageStore imageStore) {
        observer.arguments("create", i -> i
                .notNull(db, "db")
                .notNull(imageStore, "imageStore"))
                .throwWhenInvalid();
        TestGraph graph = TestGraph.create(db);
        graph.context(InsectsTestContextInternal.class).fake(ImageStore.class, imageStore);
        return new InsectsTestContext(graph);
    }

    public InsectQuery insectQuery() {
        return graph.get(InsectQuery.class);
    }

    public InsectViewQuery insectViewQuery() {
        return graph.get(InsectViewQuery.class);
    }

    public InsectCommand insectCommand() {
        return graph.get(InsectCommand.class);
    }

    public InsectEntityCommands entityCommands() {
        return graph.get(InsectEntityCommands.class);
    }

    public InsectLifeStageQuery insectLifeStageQuery() {
        return graph.get(InsectLifeStageQuery.class);
    }

    /** The receiver the shared identification pipeline hands insects' answers to. */
    public IdentificationReceiver<CatalogIdentification> identificationReceiver() {
        return graph.get(InsectIdentificationReceiver.class);
    }

    /** The keeper a catalogue photo is moved through, onto an insect page or off it. */
    public RankPhotoKeeper<?> rankPhotoKeeper() {
        return graph.get(InsectRankPhotoKeeper.class);
    }

    public InsectCatalogIdentificationTransaction catalogIdentificationTransaction() {
        return graph.get(InsectCatalogIdentificationTransaction.class);
    }

    /** What insects adds to the cross-domain catalog. */
    public CatalogContribution catalogContribution() {
        return graph.get(InsectsCatalogContribution.class);
    }
}
