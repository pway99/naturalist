package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.measurements.MoisturePercent;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.sensors.SensorName;
import com.naturalist.sensors.SensorReading;
import com.naturalist.sensors.SensorReadingId;
import com.naturalist.sensors.SensorReadingTestEntitySource;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class EcologyPatternQueryImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final EntityRef BEE = EcologyFixtureRefs.HONEY_BEE;
    private static final EntityRef BORAGE = EcologyFixtureRefs.BORAGE;
    /** A plant no fixture entry names, so a test's own entries are the only ones. */
    private static final EntityRef CLOVER = EcologyFixtureRefs.WHITE_CLOVER;
    private static final ZoneId BACKYARD = TestZoneIdentifiers.Zone.Backyard.id;
    private static final ZoneId BOX_1 = TestZoneIdentifiers.Zone.Box1.id;
    private static final PatternSubject BEE_ON_CLOVER = new PatternSubject.Between(BEE, InteractionKind.NECTAR_FROM, CLOVER);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PatternQuery patterns;
    @Wired
    JournalQuery journal;
    @Wired
    ConditionQuery conditions;

    @Test
    void forNaturalist_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> patterns.forNaturalist(null, BEE_ON_CLOVER))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("naturalist");
    }

    @Test
    void forNaturalist_nullSubject_throwsInvariantViolationException() {
        assertThatThrownBy(() -> patterns.forNaturalist(PATRICK, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("subject");
    }

    @Test
    void forNaturalist_aSubjectWithNoEntries_isAnEmptyPatternThatIsNotEnough() {
        Pattern pattern = patterns.forNaturalist(PATRICK, new PatternSubject.Of(CLOVER));

        assertThat(pattern.firstSeen()).isNull();
        assertThat(pattern.lastSeen()).isNull();
        assertThat(pattern.sightings()).isEmpty();
        assertThat(pattern.stakeouts()).isEmpty();
        assertThat(pattern.sightingsBySoil()).isEmpty();
        assertThat(pattern.sightingsBySoilTemperature()).isEmpty();
        assertThat(pattern.stakeoutRatesBySoil()).isEmpty();
        assertThat(pattern.enough()).isFalse();
    }

    @Test
    void forNaturalist_carriesTheEntriesBehindTheCounts_newestFirst() {
        SightingId early = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-01T18:00:00Z", BACKYARD);
        StakeoutId middle = stakeout(PATRICK, CLOVER, "2026-05-02T18:00:00Z", 10, BACKYARD,
                found(BEE, InteractionKind.NECTAR_FROM, 1));
        SightingId late = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-03T18:00:00Z", BOX_1);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.entries()).extracting(JournalEntry::id).containsExactly(late, middle, early);
        assertThat(pattern.sightingEntries()).containsOnlyKeys(late, early);
        assertThat(pattern.stakeoutEntries()).containsOnlyKeys(middle);
    }

    @Test
    void forNaturalist_theEntriesBehindAreTheNaturalistsOwn() {
        SightingId mine = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-01T18:00:00Z", BACKYARD);
        sighting(DELIA, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-02T18:00:00Z", BACKYARD);
        stakeout(DELIA, CLOVER, "2026-05-03T18:00:00Z", 10, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 1));

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.entries()).extracting(JournalEntry::id).containsExactly(mine);
    }

    @Test
    void forNaturalist_fixtureBorage_firstAndLastSeenAreGardenLocalDates() {
        Pattern pattern = patterns.forNaturalist(PATRICK, new PatternSubject.Of(BORAGE));

        // the first is Box 1's 2026-03-10T17:00Z (10:00 in Los Angeles); the last is 2026-04-06T20:30Z, 13:30 in Los
        // Angeles: the same date, where UTC 2026-04-07 would be wrong for later hours.
        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 3, 10));
        assertThat(pattern.lastSeen()).isEqualTo(LocalDate.of(2026, 4, 6));
        assertThat(pattern.sightings()).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                TestEcologyIdentifiers.Sightings.BoxNectar.id,
                TestEcologyIdentifiers.Sightings.BoxVisitAndPollen.id);
        assertThat(pattern.stakeouts()).containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
        assertThat(pattern.sightingsBySoil()).extracting(Pattern.Group::label, Pattern.Group::count)
                .containsExactlyInAnyOrder(tuple("backyard", 1), tuple("box1", 2));
        assertThat(pattern.stakeoutRatesBySoil()).singleElement().satisfies(group -> {
            assertThat(group.label()).isEqualTo("backyard");
            assertThat(group.perTenMinutes()).isEqualByComparingTo("4.0");
            assertThat(group.watched()).isEqualTo(Duration.ofMinutes(10));
        });
    }

    @Test
    void forNaturalist_aLateEveningSightingIsOnItsLocalDate() {
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-02T03:30:00Z", BACKYARD);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        // 03:30Z on the 2nd is 20:30 on the 1st in Los Angeles.
        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 5, 1));
        assertThat(pattern.lastSeen()).isEqualTo(LocalDate.of(2026, 5, 1));
    }

    @Test
    void forNaturalist_firstAndLastSeenSpanSightingsAndStakeoutFinds() {
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-10T18:00:00Z", BACKYARD);
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 10, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 1));
        stakeout(PATRICK, CLOVER, "2026-05-20T18:00:00Z", 10, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 1));
        stakeout(PATRICK, CLOVER, "2026-04-01T18:00:00Z", 10, BACKYARD);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        assertThat(pattern.lastSeen()).isEqualTo(LocalDate.of(2026, 5, 20));
    }

    @Test
    void forNaturalist_aStakeoutOfTwentyMinutesFindingFourBees_isTwoPerTenMinutes() {
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 20, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 4));

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.stakeoutRatesBySoil()).singleElement().satisfies(group -> {
            assertThat(group.label()).isEqualTo("backyard");
            assertThat(group.perTenMinutes()).isEqualTo(new BigDecimal("2.0"));
            assertThat(group.watched()).isEqualTo(Duration.ofMinutes(20));
            assertThat(group.entries()).hasSize(1);
        });
    }

    @Test
    void forNaturalist_anEmptyStakeout_givesZeroAndStillCountsAsTimeWatched_butIsNotSeen() {
        StakeoutId empty = stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 10, BACKYARD);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.stakeoutRatesBySoil()).singleElement().satisfies(group -> {
            assertThat(group.perTenMinutes()).isEqualTo(new BigDecimal("0.0"));
            assertThat(group.watched()).isEqualTo(Duration.ofMinutes(10));
            assertThat(group.entries()).containsExactly(empty);
        });
        assertThat(pattern.stakeouts()).containsExactly(empty);
        assertThat(pattern.firstSeen()).isNull();
        assertThat(pattern.lastSeen()).isNull();
    }

    @Test
    void forNaturalist_anEmptyStakeoutLowersTheRate_roundedHalfUpToOneDecimal() {
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 20, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 4));
        stakeout(PATRICK, CLOVER, "2026-05-04T18:00:00Z", 10, BACKYARD);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        // 4 finds in 30 minutes is 1.333 per ten minutes.
        assertThat(pattern.stakeoutRatesBySoil()).singleElement().satisfies(group -> {
            assertThat(group.perTenMinutes()).isEqualTo(new BigDecimal("1.3"));
            assertThat(group.watched()).isEqualTo(Duration.ofMinutes(30));
        });
    }

    @Test
    void forNaturalist_rateRoundsHalfUp() {
        // 1 find in 8 minutes is 1.25 per ten minutes, which rounds up to 1.3 (half-even would give 1.2).
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 8, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 1));

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.stakeoutRatesBySoil().get(0).perTenMinutes()).isEqualTo(new BigDecimal("1.3"));
    }

    @Test
    void forNaturalist_between_countsOnlyTheSubjectsFindsOfThatKind_andOnlyStakeoutsOfTheObject() {
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 10, BACKYARD,
                found(BEE, InteractionKind.NECTAR_FROM, 3), found(BEE, InteractionKind.VISITS, 5),
                found(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, InteractionKind.NECTAR_FROM, 7));
        stakeout(PATRICK, BORAGE, "2026-05-03T18:00:00Z", 10, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 9));

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.stakeouts()).hasSize(1);
        assertThat(pattern.stakeoutRatesBySoil()).singleElement()
                .satisfies(group -> assertThat(group.perTenMinutes()).isEqualTo(new BigDecimal("3.0")));
    }

    @Test
    void forNaturalist_of_countsEveryFindOfTheWatchedTarget() {
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 10, BACKYARD,
                found(BEE, InteractionKind.NECTAR_FROM, 3), found(BEE, InteractionKind.VISITS, 5));

        Pattern pattern = patterns.forNaturalist(PATRICK, new PatternSubject.Of(CLOVER));

        assertThat(pattern.stakeoutRatesBySoil().get(0).perTenMinutes()).isEqualTo(new BigDecimal("8.0"));
    }

    @Test
    void forNaturalist_between_aSightingWithTheSameParticipantsButAnotherKindIsNotCounted() {
        SightingId nectar = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-03T18:00:00Z", BACKYARD);
        sighting(PATRICK, BEE, CLOVER, InteractionKind.VISITS, "2026-05-04T18:00:00Z", BACKYARD);

        assertThat(patterns.forNaturalist(PATRICK, BEE_ON_CLOVER).sightings()).containsExactly(nectar);
        assertThat(patterns.forNaturalist(PATRICK, new PatternSubject.Of(CLOVER)).sightings()).hasSize(2);
    }

    @Test
    void forNaturalist_sightingsGroupBySoilProfile_mostFirst() {
        SightingId a = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-03T18:00:00Z", BACKYARD);
        SightingId b = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-04T18:00:00Z", BACKYARD);
        SightingId c = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-05T18:00:00Z", BOX_1);
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-06T18:00:00Z", null);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.sightingsBySoil()).extracting(Pattern.Group::label, Pattern.Group::count)
                .containsExactly(tuple("backyard", 2),
                        tuple("box1", 1));
        assertThat(pattern.sightingsBySoil().get(0).entries()).containsExactlyInAnyOrder(a, b);
        assertThat(pattern.sightingsBySoil().get(1).entries()).containsExactly(c);
        assertThat(pattern.sightings()).hasSize(4);
    }

    @Test
    void forNaturalist_soilTemperatureBands_haveTheirBoundariesAndTheDepth() {
        reading("2026-05-01T12:00:00Z", "9.9");
        reading("2026-05-02T12:00:00Z", "10.0");
        reading("2026-05-03T12:00:00Z", "20.0");
        reading("2026-05-04T12:00:00Z", "20.1");
        reading("2026-05-05T12:00:00Z", "25.0");
        SightingId under = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-01T12:00:00Z", BACKYARD);
        SightingId low = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-02T12:00:00Z", BACKYARD);
        SightingId high = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-03T12:00:00Z", BACKYARD);
        SightingId over = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-04T12:00:00Z", BACKYARD);
        SightingId hot = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-05T12:00:00Z", BACKYARD);
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-20T12:00:00Z", BACKYARD);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.sightingsBySoilTemperature()).hasSize(3);
        assertThat(pattern.sightingsBySoilTemperature().get(0).label()).isEqualTo("soil temperature at 10 in: 10–20 °C");
        assertThat(pattern.sightingsBySoilTemperature().get(0).entries()).containsExactlyInAnyOrder(low, high);
        assertThat(pattern.sightingsBySoilTemperature().get(1).label()).isEqualTo("soil temperature at 10 in: over 20 °C");
        assertThat(pattern.sightingsBySoilTemperature().get(1).entries()).containsExactlyInAnyOrder(over, hot);
        assertThat(pattern.sightingsBySoilTemperature().get(2).label()).isEqualTo("soil temperature at 10 in: under 10 °C");
        assertThat(pattern.sightingsBySoilTemperature().get(2).entries()).containsExactly(under);
        // The sighting with no reading near it is in the pattern and in the soil groups, but in no temperature group.
        assertThat(pattern.sightings()).hasSize(6);
        assertThat(pattern.sightingsBySoil()).singleElement().satisfies(group -> assertThat(group.count()).isEqualTo(6));
    }

    @Test
    void forNaturalist_fourEntriesAreNotEnough_fiveAre() {
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-01T18:00:00Z", BACKYARD);
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-02T18:00:00Z", null);
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 10, null);
        stakeout(PATRICK, CLOVER, "2026-05-04T18:00:00Z", 10, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 1));

        Pattern four = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);
        assertThat(four.sightings().size() + four.stakeouts().size()).isEqualTo(4);
        assertThat(four.enough()).isFalse();

        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-05T18:00:00Z", null);

        Pattern five = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);
        assertThat(five.enough()).isTrue();
        assertThat(Pattern.MINIMUM_ENTRIES).isEqualTo(5);
    }

    @Test
    void forNaturalist_anotherNaturalistsEntriesNeverAppear() {
        sighting(DELIA, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-01T18:00:00Z", BACKYARD);
        stakeout(DELIA, CLOVER, "2026-05-02T18:00:00Z", 10, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 6));
        SightingId mine = sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-03T18:00:00Z", BACKYARD);

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.sightings()).containsExactly(mine);
        assertThat(pattern.stakeouts()).isEmpty();
        assertThat(pattern.stakeoutRatesBySoil()).isEmpty();
        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        Pattern deliasOwn = patterns.forNaturalist(DELIA, BEE_ON_CLOVER);
        assertThat(deliasOwn.sightings()).hasSize(1);
        assertThat(deliasOwn.stakeouts()).hasSize(1);
    }

    @Test
    void forNaturalist_makesOneReadOfSightings_oneOfStakeouts_andOneConditionsCall() {
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-01T18:00:00Z", BACKYARD);
        sighting(PATRICK, BEE, CLOVER, InteractionKind.NECTAR_FROM, "2026-05-02T18:00:00Z", BOX_1);
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 10, BACKYARD, found(BEE, InteractionKind.NECTAR_FROM, 1));
        stakeout(PATRICK, CLOVER, "2026-05-04T18:00:00Z", 10, BOX_1);
        AtomicInteger sightingReads = new AtomicInteger();
        AtomicInteger stakeoutReads = new AtomicInteger();
        AtomicInteger conditionCalls = new AtomicInteger();
        JournalQuery.SightingQuery sightings = counting(JournalQuery.SightingQuery.class, journal.sightings(),
                "forNaturalistAndParticipants", sightingReads);
        JournalQuery.StakeoutQuery stakeouts = counting(JournalQuery.StakeoutQuery.class, journal.stakeouts(),
                "forNaturalistAndParticipants", stakeoutReads);
        EcologyPatternQueryImpl counted = new EcologyPatternQueryImpl(new JournalQuery() {
            @Override
            public SightingQuery sightings() {
                return sightings;
            }

            @Override
            public StakeoutQuery stakeouts() {
                return stakeouts;
            }

            @Override
            public StoryQuery stories() {
                return journal.stories();
            }

            @Override
            public SightingPhotoQuery photos() {
                return journal.photos();
            }

            @Override
            public TimelineQuery timeline() {
                return journal.timeline();
            }

            @Override
            public PendingIdentificationQuery identifications() {
                return journal.identifications();
            }
        }, counting(ConditionQuery.class, conditions, "forEntries", conditionCalls));

        Pattern pattern = counted.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.sightings()).hasSize(2);
        assertThat(pattern.stakeouts()).hasSize(2);
        assertThat(sightingReads).hasValue(1);
        assertThat(stakeoutReads).hasValue(1);
        assertThat(conditionCalls).hasValue(1);
    }

    private SightingId sighting(NaturalistName owner, EntityRef subject, EntityRef object, InteractionKind kind,
                                String at, ZoneId zone) {
        Sighting sighting = new Sighting(SightingId.create(), owner,
                List.of(new Participant(subject, null, null), new Participant(object, null, null)),
                List.of(new Interaction(subject, kind, object)), Instant.parse(at), zone, null, null, null, null);
        nte.getNamed(EcologySightingTestEntitySource.class).insert(sighting);
        return sighting.id();
    }

    @Test
    void forNaturalist_of_aStakeoutThatFoundTheParticipantIsInItsPattern_andCountsAsSeen_butGivesNoRate() {
        StakeoutId onBorage = stakeout(PATRICK, BORAGE, "2026-05-03T18:00:00Z", 10, BACKYARD,
                found(CLOVER, InteractionKind.VISITS, 2));

        Pattern pattern = patterns.forNaturalist(PATRICK, new PatternSubject.Of(CLOVER));

        assertThat(pattern.stakeouts()).containsExactly(onBorage);
        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        assertThat(pattern.lastSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        assertThat(pattern.stakeoutRatesBySoil()).isEmpty();
    }

    @Test
    void forNaturalist_of_anEmptyStakeoutOfTheParticipantCountsAsSeen() {
        stakeout(PATRICK, CLOVER, "2026-05-03T18:00:00Z", 10, BACKYARD);

        Pattern pattern = patterns.forNaturalist(PATRICK, new PatternSubject.Of(CLOVER));

        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        assertThat(pattern.lastSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
    }

    @Test
    void of_anOrganismSpottedInAZoneStakeout_isSeenButGivesNoRate() {
        StakeoutId watched = zoneStakeout("2026-05-03T18:00:00Z", spotted(CLOVER, 2));

        Pattern pattern = patterns.forNaturalist(PATRICK, new PatternSubject.Of(CLOVER));

        assertThat(pattern.stakeouts()).containsExactly(watched);
        assertThat(pattern.entries()).extracting(JournalEntry::id).containsExactly(watched);
        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        assertThat(pattern.lastSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        assertThat(pattern.stakeoutRatesBySoil()).isEmpty();
    }

    @Test
    void of_spottedWithoutACount_countsAsSeen() {
        zoneStakeout("2026-05-03T18:00:00Z", spotted(CLOVER, null));

        Pattern pattern = patterns.forNaturalist(PATRICK, new PatternSubject.Of(CLOVER));

        assertThat(pattern.firstSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
        assertThat(pattern.lastSeen()).isEqualTo(LocalDate.of(2026, 5, 3));
    }

    @Test
    void between_aZoneStakeout_isNotConsidered() {
        zoneStakeout("2026-05-03T18:00:00Z", spotted(BEE, 3), spotted(CLOVER, 1));

        Pattern pattern = patterns.forNaturalist(PATRICK, BEE_ON_CLOVER);

        assertThat(pattern.stakeouts()).isEmpty();
        assertThat(pattern.entries()).isEmpty();
        assertThat(pattern.firstSeen()).isNull();
        assertThat(pattern.stakeoutRatesBySoil()).isEmpty();
    }

    /** Patrick's stakeout of the backyard, which has a soil profile, with what was spotted there. */
    private StakeoutId zoneStakeout(String at, Spotted... spotted) {
        StakeoutInfo info = StakeoutInfo.ofZone(PATRICK, Instant.parse(at), Duration.ofMinutes(10), BACKYARD, null,
                null);
        nte.getNamed(EcologyStakeoutInfoTestEntitySource.class).insert(info);
        for (Spotted each : spotted) {
            nte.getNamed(EcologyStakeoutFindTestEntitySource.class)
                    .insert(StakeoutFind.spotted(info.id(), each.subject(), null, null, each.count()));
        }
        return info.id();
    }

    /** Something spotted, before it has the stakeout's id. */
    private record Spotted(EntityRef subject, Integer count) {
    }

    private static Spotted spotted(EntityRef subject, Integer count) {
        return new Spotted(subject, count);
    }

    private StakeoutId stakeout(NaturalistName owner, EntityRef target, String at, int minutes, ZoneId zone,
                                Found... found) {
        StakeoutInfo info = StakeoutInfo.of(owner, new Participant(target, null, null), Instant.parse(at),
                Duration.ofMinutes(minutes), zone, null, null, null);
        nte.getNamed(EcologyStakeoutInfoTestEntitySource.class).insert(info);
        for (Found each : found) {
            nte.getNamed(EcologyStakeoutFindTestEntitySource.class)
                    .insert(StakeoutFind.of(info.id(), each.subject(), each.kind(), each.count()));
        }
        return info.id();
    }

    /** What came to a stakeout, before it has the stakeout's id. */
    private record Found(EntityRef subject, InteractionKind kind, int count) {
    }

    private static Found found(EntityRef subject, InteractionKind kind, int count) {
        return new Found(subject, kind, count);
    }

    private void reading(String at, String celsius) {
        nte.getNamed(SensorReadingTestEntitySource.class).insert(new SensorReading(SensorReadingId.create(),
                SensorName.of("backyard-ec"), BACKYARD, null, Instant.parse(at), 300,
                MoisturePercent.of(new BigDecimal("40.0")), null, TemperatureCelsius.of(new BigDecimal(celsius)),
                null));
    }

    private static <T> T counting(Class<T> type, T target, String method, AtomicInteger calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, called, args) -> {
            if (called.getName().equals(method)) {
                calls.incrementAndGet();
            }
            try {
                return called.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
    }
}
