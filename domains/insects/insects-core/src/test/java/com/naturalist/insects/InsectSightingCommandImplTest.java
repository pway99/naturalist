package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.test.context.Wired;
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

    @Test
    void record_unknownSubject_isRefusedCountedAndRecordsNothing() {
        InsectSpeciesName unknown = TestInsectsIdentifiers.InsectSpecies.NotFound.name;
        long before = insectQuery.observations().forNaturalist(PAT).stream().count();
        assertThatThrownBy(() -> sightings.record(unknown, PAT, "seen today"))
                .isInstanceOf(UnknownSubjectException.class);

        assertThat(nte.counts().violations("InsectSightingCommandImpl.record.subjectExists")).as("subjectExists").hasSize(1);
        assertThat(insectQuery.observations().forNaturalist(PAT).stream().count()).isEqualTo(before);
    }
}
