package com.naturalist.plants;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.RankPhotoKeeper;
import com.naturalist.observability.Observer;
import com.naturalist.plants.cultivar.CultivarQuery;
import com.naturalist.plants.heritage.SeedLineageQuery;
import com.naturalist.plants.management.PlantProgramQuery;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituentQuery;
import com.naturalist.test.context.TestGraph;

import java.time.Clock;

/**
 * Pre-wired, in-memory read surface for the plants bounded context, for other modules' tests and
 * external adapters. A facade over one {@link TestGraph} per {@link #create} call: the wiring lives
 * once, in plants-core's {@code PlantsTestContextInternal} and its sub-context siblings (cultivar,
 * heritage, management, phytochemistry, catalog) plus the graph's reflection over the
 * {@code @DomainService} and {@code @MockDomainService} classes. Each accessor returns what the graph
 * builds, already traced.
 *
 * <p><b>Reads, and the two ports identification writes through.</b> Write-side test-data manipulation goes through
 * the supplied {@link NaturalistDatabase} and the domain's {@code *TestEntitySource} classes; do not grow write
 * methods on this class. {@link #identificationReceiver} and {@link #rankPhotoKeeper} are here so that a test of the
 * identification commands runs on the real ones.
 *
 * <p><b>Not a JUnit extension.</b> Consumers that need per-method reset wrap a
 * {@code NaturalistTestExtension} (from {@code framework-test}) alongside this context.
 */
public class PlantsTestContext {

    private static final Observer observer = Observer.forClass(PlantsTestContext.class);

    private final TestGraph graph;

    private PlantsTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
        // beside another domain's test context, two contexts on one classpath provide each of these ports
        PlantsTestContextInternal context = graph.context(PlantsTestContextInternal.class);
        context.fake(Clock.class, Clock.systemUTC());
        context.fake(DomainEvents.class, DomainEvents.immediate());
    }

    public static PlantsTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i.notNull(db, "db")).throwWhenInvalid();
        return new PlantsTestContext(db);
    }

    public PlantQuery plantQuery() {
        return graph.get(PlantQuery.class);
    }

    /** The receiver the shared identification pipeline hands plants' answers to. */
    public IdentificationReceiver<PlantCatalogIdentification> identificationReceiver() {
        return graph.get(PlantIdentificationReceiver.class);
    }

    /** The keeper a catalogue photo is moved through, onto a plant page or off it. */
    public RankPhotoKeeper<?> rankPhotoKeeper() {
        return graph.get(PlantRankPhotoKeeper.class);
    }

    public CultivarQuery cultivarQuery() {
        return graph.get(CultivarQuery.class);
    }

    public SeedLineageQuery seedLineageQuery() {
        return graph.get(SeedLineageQuery.class);
    }

    public PlantProgramQuery plantProgramQuery() {
        return graph.get(PlantProgramQuery.class);
    }

    public PhytochemicalConstituentQuery phytochemicalConstituentQuery() {
        return graph.get(PhytochemicalConstituentQuery.class);
    }
}
