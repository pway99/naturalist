package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.test.context.Wired;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectSightingCommandImplTest {

    private static final NaturalistName PAT = NaturalistName.of("pat-way");
    private static final NaturalistName MALLORY = NaturalistName.of("mallory");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectCommand.SightingCommand sightings;
    @Wired
    InsectQuery insectQuery;
    InsectRankName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

    private InsectObservationId recordedBy(NaturalistName who, String notes) {
        return sightings.record(species, who, notes);
    }

    private String notesOf(InsectObservationId id) {
        return insectQuery.observations().getByName(id).orElseThrow().notes();
    }

    @Test
    void record_insertsObservationForNaturalist() {
        InsectObservationId id = recordedBy(PAT, "seen today");

        Optional<OrganismObservation<InsectObservationId, InsectRankName>> observation = insectQuery.observations().getByName(id);
        assertThat(observation).isPresent();
        assertThat(observation.get().observedBy()).isEqualTo(PAT);
        assertThat(observation.get().subject()).isEqualTo(species);
        assertThat(observation.get().notes()).isEqualTo("seen today");
        assertThat(observation.get().identification()).isNull();
    }

    @Test
    void record_blankNotesStoredAsNull() {
        assertThat(notesOf(recordedBy(PAT, "  "))).isNull();
    }

    @Test
    void record_rejectsNullNaturalist() {
        assertThatThrownBy(() -> sightings.record(species, null, "x"))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void record_notesOverMaxLength_isRefused() {
        String tooLong = "a".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1);

        assertThatThrownBy(() -> sightings.record(species, PAT, tooLong))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("notes");
    }

    @Test
    void updateNotes_notesOverMaxLength_isRefusedAndLeavesNotesUnchanged() {
        InsectObservationId id = recordedBy(PAT, "old");
        String tooLong = "a".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1);

        assertThatThrownBy(() -> sightings.updateNotes(id, PAT, tooLong))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("notes");

        assertThat(notesOf(id)).isEqualTo("old");
    }

    @Test
    void updateNotes_ownerChangesNotes() {
        InsectObservationId id = recordedBy(PAT, "old");

        sightings.updateNotes(id, PAT, "new");

        assertThat(notesOf(id)).isEqualTo("new");
    }

    @Test
    void updateNotes_blankClearsNotes() {
        InsectObservationId id = recordedBy(PAT, "old");

        sightings.updateNotes(id, PAT, "   ");

        assertThat(notesOf(id)).isNull();
    }

    @Test
    void updateNotes_nonOwner_isRefusedNotSavedCountedAndLeavesNotesUnchanged() {
        InsectObservationId id = recordedBy(PAT, "old");

        assertNotSavedAndCounted(() -> sightings.updateNotes(id, MALLORY, "x"), "observedByViewer");

        assertThat(notesOf(id)).isEqualTo("old");
    }

    @Test
    void updateNotes_missingObservation_isRefusedNotSavedAndCounted() {
        assertNotSavedAndCounted(() -> sightings.updateNotes(InsectObservationId.create(), PAT, "x"),
                "observationFound");
    }

    /** Both failures throw the same type, whose message names neither case; each is counted under its own name. */
    private void assertNotSavedAndCounted(ThrowingCallable update, String check) {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(update)
                    .isExactlyInstanceOf(NotesNotSavedException.class)
                    .hasMessage("Notes not saved");

            Counter counter = meters.find("naturalist.invariant.check")
                    .tag("name", "InsectSightingCommandImpl.updateNotes." + check)
                    .tag("outcome", "violated")
                    .counter();
            assertThat(counter).as(check).isNotNull();
            assertThat(counter.count()).as(check).isEqualTo(1.0);
        } finally {
            Metrics.removeRegistry(meters);
        }
    }

    @Test
    void updateNotes_rejectsNullViewer() {
        InsectObservationId id = recordedBy(PAT, "old");

        assertThatThrownBy(() -> sightings.updateNotes(id, null, "x"))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void record_unknownSubject_isRefusedCountedAndRecordsNothing() {
        InsectSpeciesName unknown = TestInsectsIdentifiers.InsectSpecies.NotFound.name;
        long before = insectQuery.observations().forNaturalist(PAT).stream().count();
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> sightings.record(unknown, PAT, "seen today"))
                    .isInstanceOf(UnknownSubjectException.class);

            Counter refused = meters.find("naturalist.invariant.check")
                    .tag("name", "InsectSightingCommandImpl.record.subjectExists")
                    .tag("outcome", "violated")
                    .counter();
            assertThat(refused).as("subjectExists").isNotNull();
            assertThat(refused.count()).as("subjectExists").isEqualTo(1.0);
        } finally {
            Metrics.removeRegistry(meters);
        }
        assertThat(insectQuery.observations().forNaturalist(PAT).stream().count()).isEqualTo(before);
    }
}
