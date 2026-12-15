package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class IdentificationTypesTest {

    private static final Identification.Candidate RUNNER_UP =
            new Identification.Candidate("Phidippus regius", "regal jumping spider", 0.2);

    private static ProposedAnswer proposed() {
        return new ProposedAnswer(
                new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Salticidae", "Phidippus",
                        "Phidippus audax"),
                "SPECIES",
                "bold jumping spider",
                new Description("p", "e", "s", "u"),
                List.of("white abdominal spot"),
                0.82,
                "Iridescent green chelicerae and a white spot on the abdomen.",
                List.of(RUNNER_UP),
                null,
                null,
                null,
                Map.of());
    }

    private static PlacedAnswer placed(String target) {
        return new PlacedAnswer(proposed(), null, NaturalistName.of("pat"), target, null, null, null,
                Instant.parse("2026-12-15T12:00:00Z"), FileName.of("photo.jpg"));
    }

    /** The names of every violation the Observer finds walking {@code value}, without the observation prefix. */
    private static Set<String> violationsOf(Observable value) {
        MethodObserver methodObserver = Observer.forClass(IdentificationTypesTest.class).forMethod("violationsOf");
        return methodObserver.observable(value, "value").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    @Test
    void placedAnswer_valid() {
        assertThat(violationsOf(placed("the spider on the fence"))).isEmpty();
    }

    @Test
    void placedAnswer_withNoStoredFile_isValid_nameOnly() {
        PlacedAnswer nameOnly = new PlacedAnswer(proposed(), null, NaturalistName.of("pat"), "the spider", null, null,
                null, Instant.parse("2026-12-15T12:00:00Z"), null);

        assertThat(violationsOf(nameOnly)).isEmpty();
    }

    @Test
    void received_carriesTheMachineIdentification() {
        EntityRef landing = new EntityRef(new IdentificationTypesTestDomain(), EolTaxonName.of("araneae"));

        assertThat(violationsOf(new IdentificationOutcome.Received(landing, null, true, proposed().toIdentification())))
                .isEmpty();
        assertThat(violationsOf(new IdentificationOutcome.Received(landing, null, true, null)))
                .contains(".value.identification");
    }

    private record IdentificationTypesTestDomain() implements DomainId {
        @Override
        public String value() {
            return "arachnids";
        }
    }

    @Test
    void placedAnswer_blankTarget_isInvalid() {
        assertThat(violationsOf(placed("   "))).contains(".value.target");
    }

    @Test
    void placedAnswer_targetOver200_isInvalid() {
        assertThat(violationsOf(placed("a".repeat(IdentificationCommand.MAX_TARGET_LENGTH + 1))))
                .contains(".value.target");
        assertThat(violationsOf(placed("  " + "a".repeat(IdentificationCommand.MAX_TARGET_LENGTH) + "  ")))
                .isEmpty();
    }

    @Test
    void notKept_revealsAddress_carriesWhatWasSeen() {
        IdentificationOutcome outcome = new IdentificationOutcome.NotKept(
                IdentificationOutcome.Reason.REVEALS_ADDRESS, proposed(), null, "a house number, 1412", null);

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.NotKept.class, notKept -> {
            assertThat(notKept.reason()).isEqualTo(IdentificationOutcome.Reason.REVEALS_ADDRESS);
            assertThat(notKept.addressSeen()).isEqualTo("a house number, 1412");
        });
        assertThat(violationsOf(outcome)).isEmpty();
        assertThat(violationsOf(new IdentificationOutcome.NotKept(
                IdentificationOutcome.Reason.REVEALS_ADDRESS, proposed(), null, null, null)))
                .contains(".value.addressSeen");
    }

    @Test
    void notKept_noReceiver_requiresTheAnswer() {
        assertThat(violationsOf(new IdentificationOutcome.NotKept(
                IdentificationOutcome.Reason.NO_RECEIVER, proposed(), null, null, null))).isEmpty();
        assertThat(violationsOf(new IdentificationOutcome.NotKept(
                IdentificationOutcome.Reason.NO_RECEIVER, null, null, null, null)))
                .contains(".value.answer");
    }

    @Test
    void notKept_modelNote_isBounded() {
        String longest = "a".repeat(IdentificationOutcome.NotKept.MAX_MODEL_NOTE_LENGTH);
        assertThat(violationsOf(new IdentificationOutcome.NotKept(
                IdentificationOutcome.Reason.NOT_FOUND, null, null, null, longest))).isEmpty();
        assertThat(violationsOf(new IdentificationOutcome.NotKept(
                IdentificationOutcome.Reason.NOT_FOUND, null, null, null, longest + "a")))
                .contains(".value.modelNote");
    }

    @Test
    void proposedAnswer_toIdentification_keepsConfidenceAndAlternatives() {
        Identification identification = proposed().toIdentification();

        assertThat(identification.confidence()).isEqualTo(0.82);
        assertThat(identification.evidence()).isEqualTo("Iridescent green chelicerae and a white spot on the abdomen.");
        assertThat(identification.alternatives()).containsExactly(RUNNER_UP);
    }
}
