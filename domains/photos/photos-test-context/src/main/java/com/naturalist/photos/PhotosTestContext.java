package com.naturalist.photos;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.test.context.TestGraph;

/**
 * Pre-wired, in-memory surface for the photos domain, exposing the {@link PhotoQuery} and the {@link PhotoCommand}. A
 * facade over one {@link TestGraph} per {@link #create} call: the wiring lives once, in photos-core's
 * {@code PhotosTestContextInternal} plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes. The {@link ImageStore}, the one outside-world port, is the caller's.
 *
 * <p>Test data goes into the supplied database through {@code PhotoTestEntitySource}; do not grow write methods on
 * this class.
 */
public class PhotosTestContext {

    private static final Observer observer = Observer.forClass(PhotosTestContext.class);

    private final TestGraph graph;

    private PhotosTestContext(TestGraph graph) {
        this.graph = graph;
    }

    /** A context whose photos are stored through {@code imageStore}. */
    public static PhotosTestContext create(NaturalistDatabase db, ImageStore imageStore) {
        observer.arguments("create", i -> i
                .notNull(db, "db")
                .notNull(imageStore, "imageStore"))
                .throwWhenInvalid();
        TestGraph graph = TestGraph.create(db);
        graph.context(PhotosTestContextInternal.class).fake(ImageStore.class, imageStore);
        return new PhotosTestContext(graph);
    }

    public PhotoQuery photoQuery() {
        return graph.get(PhotoQuery.class);
    }

    public PhotoCommand photoCommand() {
        return graph.get(PhotoCommand.class);
    }
}
