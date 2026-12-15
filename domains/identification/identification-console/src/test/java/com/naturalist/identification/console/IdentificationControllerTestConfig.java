package com.naturalist.identification.console;

import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.TestDirectories;
import com.naturalist.vision.ImageMetadata;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Spring Boot test composition for {@link IdentificationController} slice tests ({@code @WebMvcTest}): the
 * controller over a scripted {@link IdentificationCommand} (the pipeline's own behaviour is covered in
 * identification-core), a real filesystem image store for the edge's storable check, and a linker that names the
 * landing rank, rendered through the shared {@link ConsoleSliceRenderConfiguration}.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class IdentificationControllerTestConfig {

    /** The slice's Observer counts; registered by the slice test. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    static final Path IMAGE_ROOT = createImageRoot();

    static final FilesystemImageStore IMAGE_STORE = new FilesystemImageStore(IMAGE_ROOT, Resilience.noOp());

    /** The command the controller calls; each test scripts its answer. */
    static final ScriptedIdentificationCommand COMMAND = new ScriptedIdentificationCommand();

    /**
     * Links a ref to {@code /linked/<slug>}, so a test sees which rank the naturalist landed on; the slug
     * {@code unlinked} is a rank no console links.
     */
    static final EntityRefLinker LINKER = ref -> "unlinked".equals(NamedValues.value(ref.name())) ? null
            : "/linked/" + NamedValues.value(ref.name());

    private static Path createImageRoot() {
        try {
            return TestDirectories.create("identification-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    IdentificationController identificationController() {
        return new IdentificationController(COMMAND, LINKER, IMAGE_STORE);
    }

    /** One identify call, as the command received it. */
    record Call(ImageMetadata metadata, NaturalistName naturalist, String target, @Nullable String notes,
                @Nullable GridCell area) {
    }

    /** Records each call and answers with the scripted outcome (or throws what the script throws). */
    static final class ScriptedIdentificationCommand implements IdentificationCommand {

        final List<Call> calls = new ArrayList<>();

        private Supplier<IdentificationOutcome> answer = () -> {
            throw new IllegalStateException("no outcome scripted");
        };

        void reset() {
            calls.clear();
            answer = () -> {
                throw new IllegalStateException("no outcome scripted");
            };
        }

        void answers(IdentificationOutcome outcome) {
            answer = () -> outcome;
        }

        void throwing(RuntimeException failure) {
            answer = () -> {
                throw failure;
            };
        }

        @Override
        public IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                              String target, @Nullable String notes, @Nullable GridCell area,
                                              Keep keep) {
            calls.add(new Call(metadata, naturalist, target, notes, area));
            return answer.get();
        }
    }
}
