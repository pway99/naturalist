package com.naturalist.identification;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.test.context.TestGraph;

import java.time.Clock;
import java.util.List;

/**
 * The identification services other domains' tests use, over the shared language model mock. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives once, in identification-core's test context plus the
 * graph's reflection over the {@code @DomainService} classes.
 *
 * <p>{@link #rankPhotoCommand()} and {@link #rankPhotoQuery()} are the real ones, over the photos in the supplied
 * database ({@code PhotoTestEntitySource}) and one {@link RankPhotoKeeperMock} per organism domain: put a photo on a
 * rank with {@code place} and read where it ended up from the same mock. A move to an EOL page lands on the one rank of
 * the {@link IdentificationReceiverMock} its lineage routes to, which that domain's keeper then holds.
 */
public class IdentificationTestContext {

    private static final Observer observer = Observer.forClass(IdentificationTestContext.class);

    private final TestGraph graph;
    private final RankPhotoKeeperMock insectPhotos = RankPhotoKeeperMock.insects();
    private final RankPhotoKeeperMock arachnidPhotos = RankPhotoKeeperMock.arachnids();
    private final RankPhotoKeeperMock plantPhotos = RankPhotoKeeperMock.plants();
    private final RankPhotoKeeperMock vertebratePhotos = RankPhotoKeeperMock.vertebrates();
    private final IdentificationReceiverMock insectReceiver = IdentificationReceiverMock.insects();
    private final IdentificationReceiverMock arachnidReceiver = IdentificationReceiverMock.arachnids();
    private final IdentificationReceiverMock plantReceiver = IdentificationReceiverMock.plants();
    private final IdentificationReceiverMock vertebrateReceiver = IdentificationReceiverMock.vertebrates();

    private IdentificationTestContext(TestGraph graph) {
        this.graph = graph;
        IdentificationTestContextInternal context = graph.context(IdentificationTestContextInternal.class);
        context.keepers(List.of(insectPhotos, arachnidPhotos, plantPhotos, vertebratePhotos));
        context.receivers(List.of(insectReceiver, arachnidReceiver, plantReceiver, vertebrateReceiver));
        insectReceiver.whenCommitted(() -> insectPhotos.catalogue(insectReceiver.ref()));
        arachnidReceiver.whenCommitted(() -> arachnidPhotos.catalogue(arachnidReceiver.ref()));
        plantReceiver.whenCommitted(() -> plantPhotos.catalogue(plantReceiver.ref()));
        vertebrateReceiver.whenCommitted(() -> vertebratePhotos.catalogue(vertebrateReceiver.ref()));
        // beside another domain's test context, two contexts on one classpath provide a clock
        context.fake(Clock.class, Clock.systemUTC());
    }

    public static IdentificationTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new IdentificationTestContext(TestGraph.create(db));
    }

    /** A context whose services store and read images through {@code imageStore}. */
    public static IdentificationTestContext create(NaturalistDatabase db, ImageStore imageStore) {
        observer.arguments("create", i -> i
                .notNull(db, "db")
                .notNull(imageStore, "imageStore"))
                .throwWhenInvalid();
        TestGraph graph = TestGraph.create(db);
        graph.context(IdentificationTestContextInternal.class).fake(ImageStore.class, imageStore);
        return new IdentificationTestContext(graph);
    }

    public RankDescriptionWriter rankDescriptionWriter() {
        return graph.get(RankDescriptionWriter.class);
    }

    public RankPhotoCommand rankPhotoCommand() {
        return graph.get(RankPhotoCommand.class);
    }

    public RankPhotoQuery rankPhotoQuery() {
        return graph.get(RankPhotoQuery.class);
    }

    /** The insect ranks' photos, as {@link #rankPhotoCommand()} finds, keeps and removes them. */
    public RankPhotoKeeperMock insectPhotos() {
        return insectPhotos;
    }

    /** The arachnid ranks' photos. */
    public RankPhotoKeeperMock arachnidPhotos() {
        return arachnidPhotos;
    }

    /** The plant ranks' photos. */
    public RankPhotoKeeperMock plantPhotos() {
        return plantPhotos;
    }

    /** The vertebrate ranks' photos: birds and reptiles. */
    public RankPhotoKeeperMock vertebratePhotos() {
        return vertebratePhotos;
    }

    /** The insects domain's receiver: an EOL page of an insect lands on its {@code ref()}. */
    public IdentificationReceiverMock insectReceiver() {
        return insectReceiver;
    }

    /** The arachnids domain's receiver. */
    public IdentificationReceiverMock arachnidReceiver() {
        return arachnidReceiver;
    }

    /** The plants domain's receiver. */
    public IdentificationReceiverMock plantReceiver() {
        return plantReceiver;
    }

    /** The vertebrates domain's receiver. */
    public IdentificationReceiverMock vertebrateReceiver() {
        return vertebrateReceiver;
    }

    /** Empties every mock, for a slice whose tests share one context; call it before each test. */
    public void forget() {
        List.of(insectPhotos, arachnidPhotos, plantPhotos, vertebratePhotos).forEach(RankPhotoKeeperMock::forget);
        List.of(insectReceiver, arachnidReceiver, plantReceiver, vertebrateReceiver)
                .forEach(IdentificationReceiverMock::forget);
    }
}
