package com.naturalist.ecology.journal;

import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What the stakeout rows read as and refuse, for the rows the contract cannot store. */
class EcologyStakeoutDboTest {

    private static final Observer observer = Observer.forClass(EcologyStakeoutDboTest.class);

    private final ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();

    private static EcologyStakeoutFindDbo spottedRow() {
        EcologyStakeoutFindDbo row = new EcologyStakeoutFindDbo();
        row.id = StakeoutFindId.create().toString();
        row.stakeoutId = StakeoutId.create().toString();
        row.words = "tiny green beetle";
        return row;
    }

    private static EcologyStakeoutInfoDbo zoneRow() {
        EcologyStakeoutInfoDbo row = new EcologyStakeoutInfoDbo();
        row.id = StakeoutId.create().toString();
        row.observedBy = "pat";
        row.startedOn = Instant.parse("2026-07-01T12:00:00Z");
        row.durationSeconds = 600L;
        row.zoneId = ZoneId.create().toString();
        return row;
    }

    private static List<String> violations(String method, Observable row) {
        MethodObserver methodObserver = observer.forMethod(method);
        InvariantObservation result = methodObserver.observable(row, "subject");
        return List.copyOf(result.violationNamesRemovingPrefix(methodObserver.observationPoint()));
    }

    /** Words alone would stand in for a stored name that cannot be read, and saving them would erase it. */
    @Test
    void aSpottedReferenceThatCannotBeResolved_readsAsAnInvalidFind() {
        EcologyStakeoutFindDbo row = spottedRow();
        row.subjectDomain = "fungi";
        row.subjectRank = "SPECIES";
        row.subjectName = "amanita-muscaria";

        assertThat(row.toEntity(codec).found()).isNull();
    }

    @Test
    void anUnknownPlaceLooked_readsAsAnInvalidFind() {
        EcologyStakeoutFindDbo row = spottedRow();
        row.lookedWhere = "UNDER_THE_SEA";

        assertThat(row.toEntity(codec).found()).isNull();
    }

    @Test
    void aSpottedRowInWordsOnly_isAccepted() {
        assertThat(violations("aSpottedRowInWordsOnly_isAccepted", spottedRow())).isEmpty();
    }

    @Test
    void aVisitorRowWithWords_isRefused() {
        EcologyStakeoutFindDbo row = spottedRow();
        row.subjectDomain = "insects";
        row.subjectRank = "SPECIES";
        row.subjectName = "apis-mellifera";
        row.kind = InteractionKind.VISITS.name();
        row.count = 1;

        assertThat(violations("aVisitorRowWithWords_isRefused", row)).containsExactly(".subject.visitorOrSpotted");
    }

    @Test
    void aFindRowWithNeitherNameNorWords_isRefused() {
        EcologyStakeoutFindDbo row = spottedRow();
        row.words = null;

        assertThat(violations("aFindRowWithNeitherNameNorWords_isRefused", row))
                .containsExactly(".subject.visitorOrSpotted");
    }

    @Test
    void aZoneRow_isAccepted() {
        assertThat(violations("aZoneRow_isAccepted", zoneRow())).isEmpty();
    }

    @Test
    void aStakeoutRowWithNeitherTargetNorZone_isRefused() {
        EcologyStakeoutInfoDbo row = zoneRow();
        row.zoneId = null;

        assertThat(violations("aStakeoutRowWithNeitherTargetNorZone_isRefused", row))
                .containsExactly(".subject.targetOrZone");
    }
}
