package com.naturalist.insects;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.fieldnotes.Description;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.TestDirectories;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.function.Function;

/**
 * Spring Boot test composition for {@link InsectsController} slice tests
 * ({@code @WebMvcTest}). Wires the controller from the in-memory test contexts —
 * no {@code DomainServiceScan}, no database, and deliberately no Spring Security.
 * Full-page JTE rendering comes from the shared
 * {@link ConsoleSliceRenderConfiguration} (app layout + this module's templates),
 * so this class carries only the domain-specific wiring.
 *
 * <p>The controller reads the signed-in naturalist from the
 * {@code "naturalist.currentNaturalistName"} request attribute (see
 * {@link InsectsController}), so slice tests set that attribute directly rather
 * than standing up a security filter chain.
 *
 * <p>This is a {@code @SpringBootConfiguration} so {@code @WebMvcTest} discovers
 * it as the context anchor.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class InsectsControllerTestConfig {

    /**
     * The slice's single in-memory database, exposed as a {@code static} so the slice
     * test can {@code @RegisterExtension} this very instance (JUnit then resets it per
     * test) while the beans below wire from it. It is a {@link NaturalistTestExtension}
     * — a {@link com.naturalist.data.NaturalistDatabase} subtype — obtained via
     * {@code NaturalistTestExtension.create()}, the sanctioned test-DB acquisition; a
     * bare {@code NaturalistDatabase.create()} in test sources is rejected by the
     * {@code AcquireDatabaseViaExtension} enforcement recipe. The in-memory sources
     * lazy-load their JSON fixtures on first access.
     */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /** A per-JVM temp directory the slice's {@link #IMAGE_STORE} writes uploads under. */
    static final Path IMAGE_ROOT = createImageRoot();

    /** The {@link com.naturalist.observation.ImageStore} the insects context is built with. */
    static final FilesystemImageStore IMAGE_STORE = new FilesystemImageStore(IMAGE_ROOT, Resilience.noOp());

    /** The journal the rank pages read the signed-in naturalist's own sightings from: a test puts them here. */
    static final InsectsJournalQueryFake JOURNAL = new InsectsJournalQueryFake();

    /**
     * The insects context the controller bean is built from, exposed so slice tests can read
     * state back through {@code INSECTS.insectQuery()} after driving the controller.
     */
    static final InsectsTestContext INSECTS = InsectsTestContext.create(DATABASE, IMAGE_STORE);

    /**
     * Records {@code naturalist}'s observation of {@code subject} straight through the observation port, as an
     * identification does: the species page no longer writes one, and its notes form edits what is already there.
     */
    static InsectObservationId observed(InsectRankName subject, NaturalistName naturalist, @Nullable String notes) {
        InsectObservationId id = InsectObservationId.create();
        INSECTS.insectCommand().observations().insert(new OrganismObservation<>(id, naturalist, subject, Instant.now(),
                notes, null, null, null));
        return id;
    }

    /**
     * What the slice's {@code descriptions().redescribe(rank)} does: a test sets it to answer a description or throw
     * what the command would. It stands in for the command that calls EOL and a model; every other command is the
     * real one. A test that sets it clears it afterwards.
     */
    static volatile Function<InsectRankName, Description> redescribe = rank -> {
        throw new IllegalStateException("no redescribe behaviour set");
    };

    private static InsectCommand.DescriptionCommand stubbedDescriptions() {
        return rank -> redescribe.apply(rank);
    }

    /** The real command, but for {@code descriptions()}: that answers {@link #redescribe}. */
    private static InsectCommand commandWithStubbedDescriptions() {
        InsectCommand real = INSECTS.insectCommand();
        InsectCommand.DescriptionCommand stub = stubbedDescriptions();
        return (InsectCommand) Proxy.newProxyInstance(InsectCommand.class.getClassLoader(),
                new Class<?>[]{InsectCommand.class}, (proxy, method, args) -> {
                    if ("descriptions".equals(method.getName())) {
                        return stub;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private static Path createImageRoot() {
        try {
            return TestDirectories.create("insects-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    InsectsController insectsController() {
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        CladesTestContext clades = CladesTestContext.create(DATABASE);
        return new InsectsController(
                INSECTS.insectQuery(),
                INSECTS.insectViewQuery(),
                INSECTS.insectCommand(),
                clades.treeOfLifeQuery(),
                library.glossaryTermQuery(),
                JOURNAL);
    }

    @Bean
    InsectRedescribeController insectRedescribeController() {
        return new InsectRedescribeController(INSECTS.insectQuery(), commandWithStubbedDescriptions());
    }
}
