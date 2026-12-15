package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.test.context.Wired;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;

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
    InsectCommand.ObservationCommand observations;
    @Wired
    InsectQuery insectQuery;
    InsectRankName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

    private InsectObservationId recordedBy(NaturalistName who, String notes) {
        InsectObservationId id = InsectObservationId.create();
        observations.insert(new OrganismObservation<>(id, who, species, Instant.now(), notes, null, null, null));
        return id;
    }

    private String notesOf(InsectObservationId id) {
        return insectQuery.observations().getByName(id).orElseThrow().notes();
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
        assertThatThrownBy(update)
                .isExactlyInstanceOf(NotesNotSavedException.class)
                .hasMessage("Notes not saved");

        assertThat(nte.counts().violations("InsectSightingCommandImpl.updateNotes." + check)).as(check).hasSize(1);
    }

    @Test
    void updateNotes_rejectsNullViewer() {
        InsectObservationId id = recordedBy(PAT, "old");

        assertThatThrownBy(() -> sightings.updateNotes(id, null, "x"))
                .isInstanceOf(InvariantViolationException.class);
    }
}
