package com.naturalist.identification.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.IdentifyRow;
import com.naturalist.ecology.journal.Interaction;
import com.naturalist.ecology.journal.JournalCommand;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.TestDirectories;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Spring Boot test composition for {@link IdentificationController} slice tests ({@code @WebMvcTest}): the
 * controller over a scripted journal (recording a sighting identified from a photo is covered in ecology-core), a
 * real filesystem image store for the edge's storable check, rendered through the shared
 * {@link ConsoleSliceRenderConfiguration}.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class IdentificationControllerTestConfig {

    /** The slice's Observer counts; registered by the slice test. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    static final Path IMAGE_ROOT = createImageRoot();

    static final FilesystemImageStore IMAGE_STORE = new FilesystemImageStore(IMAGE_ROOT, Resilience.noOp());

    /** The journal's sighting command the controller calls; each test scripts its answer. */
    static final ScriptedSightingCommand SIGHTINGS = new ScriptedSightingCommand();

    private static Path createImageRoot() {
        try {
            return TestDirectories.create("identification-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    IdentificationController identificationController() {
        return new IdentificationController(new ScriptedJournal(), IMAGE_STORE);
    }

    /** One recordIdentified call, as the journal received it. */
    record Call(NaturalistName naturalist, List<Participant> searched, List<Interaction> interactions,
                Instant observedOn, @Nullable ZoneId zone, @Nullable SubZoneName subZone, @Nullable GridCell area,
                @Nullable String notes, IdentifyRow row) {
    }

    /** The journal: only its sighting command is reached from the identify page. */
    private static final class ScriptedJournal implements JournalCommand {

        @Override
        public SightingCommand sightings() {
            return SIGHTINGS;
        }

        @Override
        public StakeoutCommand stakeouts() {
            throw new UnsupportedOperationException("the identify page records no stakeout");
        }

        @Override
        public StoryCommand stories() {
            throw new UnsupportedOperationException("the identify page writes no story");
        }

        @Override
        public PhotoCommand photos() {
            throw new UnsupportedOperationException("the identify page adds photos only through recordIdentified");
        }

        @Override
        public PendingIdentificationCommand identifications() {
            throw new UnsupportedOperationException("the identify page only submits");
        }
    }

    /** Records each recordIdentified call and answers with the scripted outcome (or throws what the script throws). */
    static final class ScriptedSightingCommand implements JournalCommand.SightingCommand {

        final List<Call> calls = new ArrayList<>();

        private Supplier<PendingIdentificationId> answer = () -> {
            throw new IllegalStateException("no outcome scripted");
        };

        void reset() {
            calls.clear();
            answer = () -> {
                throw new IllegalStateException("no outcome scripted");
            };
        }

        void answers(PendingIdentificationId outcome) {
            answer = () -> outcome;
        }

        void throwing(RuntimeException failure) {
            answer = () -> {
                throw failure;
            };
        }

        @Override
        public PendingIdentificationId recordIdentified(NaturalistName naturalist, List<Participant> searched,
                                                        List<Interaction> interactions, Instant observedOn,
                                                        @Nullable ZoneId zone, @Nullable SubZoneName subZone,
                                                        @Nullable GridCell area, @Nullable String notes,
                                                        IdentifyRow row) {
            calls.add(new Call(naturalist, searched, interactions, observedOn, zone, subZone, area, notes, row));
            return answer.get();
        }

        @Override
        public SightingId record(NaturalistName naturalist, List<Participant> participants,
                                 List<Interaction> interactions, Instant observedOn, @Nullable ZoneId zone,
                                 @Nullable SubZoneName subZone, @Nullable String notes) {
            throw new UnsupportedOperationException("the identify page records only identified sightings");
        }

        @Override
        public PendingIdentificationId correctIdentified(NaturalistName viewer, SightingId id,
                                                         UnaryOperator<Sighting> change, IdentifyRow row) {
            throw new UnsupportedOperationException("the identify page corrects nothing");
        }

        @Override
        public void correct(NaturalistName viewer, Sighting corrected) {
            throw new UnsupportedOperationException("the identify page corrects nothing");
        }

        @Override
        public void correct(NaturalistName viewer, SightingId id, UnaryOperator<Sighting> change) {
            throw new UnsupportedOperationException("the identify page corrects nothing");
        }

        @Override
        public void correctIdentification(NaturalistName viewer, SightingId id, EntityRef from, EntityRef to) {
            throw new UnsupportedOperationException("the identify page corrects nothing");
        }

        @Override
        public void correctIdentification(NaturalistName viewer, SightingId id, EntityRef from,
                                          Supplier<EntityRef> to) {
            throw new UnsupportedOperationException("the identify page corrects nothing");
        }

        @Override
        public void delete(NaturalistName viewer, SightingId id) {
            throw new UnsupportedOperationException("the identify page deletes nothing");
        }
    }
}
