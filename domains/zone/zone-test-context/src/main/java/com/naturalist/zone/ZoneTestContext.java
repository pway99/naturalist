package com.naturalist.zone;

import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.test.context.TestGraph;

import java.util.Optional;

/**
 * Pre-wired, in-memory surface for the zone bounded context, exposing the {@link ZoneQuery} and the
 * {@link ZoneCommand}. A facade over one {@link TestGraph} per {@link #create} call: the wiring lives once, in zone-core's
 * {@code ZoneTestContextInternal} plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes.
 *
 * <p>Test data goes into the supplied database through the zone {@code *TestEntitySource} classes; do not
 * grow write methods on this class.
 *
 * <p>The {@link ImageStore} is the one outside-world port the zone reaches, for its photo gallery, whose photos are
 * stored through the photos domain (photos-test-context, in the same graph). {@link #create(NaturalistDatabase)}
 * hands the graph a store that holds nothing and refuses every write ({@link InvariantViolationException}, so the photo command skips the upload as it does any refused one), for the
 * callers that only read zones; {@link #create(NaturalistDatabase, ImageStore)} hands it the caller's.
 */
public class ZoneTestContext {

    private static final Observer observer = Observer.forClass(ZoneTestContext.class);

    private final TestGraph graph;

    private ZoneTestContext(TestGraph graph) {
        this.graph = graph;
    }

    /** A context whose image store holds nothing and refuses every write: for callers that only read zones. */
    public static ZoneTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return build(db, new NoImageStore());
    }

    /** A context whose photo gallery stores through {@code imageStore}. */
    public static ZoneTestContext create(NaturalistDatabase db, ImageStore imageStore) {
        observer.arguments("create", i -> i
                .notNull(db, "db")
                .notNull(imageStore, "imageStore"))
                .throwWhenInvalid();
        return build(db, imageStore);
    }

    private static ZoneTestContext build(NaturalistDatabase db, ImageStore imageStore) {
        TestGraph graph = TestGraph.create(db);
        graph.context(ZoneTestContextInternal.class).fake(ImageStore.class, imageStore);
        return new ZoneTestContext(graph);
    }

    public ZoneQuery zoneQuery() {
        return graph.get(ZoneQuery.class);
    }

    public ZoneCommand zoneCommand() {
        return graph.get(ZoneCommand.class);
    }

    /** An {@link ImageStore} that holds nothing: every read finds nothing and every write is refused. */
    private static final class NoImageStore implements ImageStore {

        private static final Observer observer = Observer.forClass(NoImageStore.class);

        @Override
        public FileName store(String space, ImageUpload upload) {
            observer.refused("store", "imageStoreGiven")
                    .throwWhenInvalid(InvariantViolationException::new);
            throw new IllegalStateException("A refused write did not throw");
        }

        @Override
        public Optional<StoredImage> read(String space, FileName name, ImageVariant variant) {
            return Optional.empty();
        }

        @Override
        public void requireStorable(ImageUpload upload) {
            observer.refused("requireStorable", "imageStoreGiven")
                    .throwWhenInvalid(InvariantViolationException::new);
            throw new IllegalStateException("A refused write did not throw");
        }

        @Override
        public void delete(String space, FileName name) {
            // holds nothing, so there is nothing to remove
        }

        @Override
        public void move(String fromSpace, String toSpace, FileName name) {
            // holds nothing, so the source never holds the image
            observer.refused("move", "sourcePresent")
                    .throwWhenInvalid(InvariantViolationException::new);
            throw new IllegalStateException("A refused move did not throw");
        }
    }
}
