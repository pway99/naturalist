package com.naturalist.identification;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyReleaseTestEntitySource;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolSynonym;
import com.naturalist.authority.eol.hierarchy.EolSynonymTestEntitySource;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonTestEntitySource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationId;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.CitationAssociationTestEntitySource;
import com.naturalist.library.CitationTestEntitySource;
import com.naturalist.library.LibraryCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.usage.LimitKind;
import com.naturalist.usage.UsageCounter;
import com.naturalist.usage.UsageCounterName;
import com.naturalist.usage.UsageCounterTestEntitySource;
import com.naturalist.usage.UsageEvent;
import com.naturalist.usage.UsageEventTestEntitySource;
import com.naturalist.usage.UsageScope;
import com.naturalist.usage.WindowKind;
import com.naturalist.vision.UnreadableImageException;
import com.naturalist.vision.VisionServiceMock;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The pipeline over the real services it calls, each from its own test context: EOL's hierarchy over the seed slice,
 * the library and the usage budget. The test reads what they hold afterwards.
 *
 * <p>The rest is the outside world and what it needs: the shared language model and image store mocks, a fixed clock,
 * and this module's one {@link IdentificationReceiverMock}, since the organism domains implement that port. What no
 * shared piece can stage is staged here: {@link GateResilience}, {@link ReleaseFailingBudget} and
 * {@link #commandPlacing}.
 */
class IdentificationCommandImplTest {

    private static final NaturalistName PAT = NaturalistName.of("pat");
    private static final ImageMetadata METADATA = new ImageMetadata("backyard, Redding CA", null);
    private static final Instant NEXT_MIDNIGHT = Instant.parse("2026-12-16T00:00:00Z");
    private static final FollowUpTurn RESOLVE_FEATURES = new FollowUpTurn("{\"features\": []}",
            new FollowUpTurn.ToolSchemaText("resolve_features", "Resolve features", "{\"type\": \"object\"}"));

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Clock clock = Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC);

    @Fake(Resilience.class)
    GateResilience gates = new GateResilience();

    @Fake(ImageStore.class)
    ImageStoreMock store = new ImageStoreMock();

    @Wired
    VisionServiceMock vision;

    @Wired
    EolHierarchyQuery eol;

    private final IdentificationReceiverMock insects = IdentificationReceiverMock.insects();
    private final IdentificationReceiverMock arachnids = IdentificationReceiverMock.arachnids().alwaysExplain();
    private final IdentificationReceiverMock plants = IdentificationReceiverMock.plants();
    private final List<IdentificationReceiver<?>> receivers = List.of(insects, arachnids, plants);

    /** The citations the library is seeded with; {@link #cited()} answers only what a test adds. */
    private Set<CitationAssociationId> seededCitations;

    @BeforeEach
    void handOverReceivers() {
        seededCitations = nte.getNamed(CitationAssociationTestEntitySource.class).entityStream()
                .map(CitationAssociation::id)
                .collect(Collectors.toSet());
        nte.context(IdentificationTestContextInternal.class).receivers(receivers);
        vision.answer(SPIDER).answerFollowUp("{\"resolutions\": []}");
    }

    /** True of every test here: the pipeline keeps names and ranks only, and a photo is never a correction. */
    @AfterEach
    void noPhotoMoved_andNoReceiverAskedForBothAPhotoAndAPage() {
        assertThat(store.calls()).as("the pipeline never moves a photo").noneMatch(call -> call.startsWith("move"));
        for (IdentificationReceiverMock receiver : List.of(insects, arachnids, plants)) {
            boolean photo = !receiver.followUpsAsked().isEmpty() || !receiver.answers().isEmpty();
            boolean page = !receiver.asked().isEmpty() || !receiver.pages().isEmpty();
            assertThat(photo && page).as("one flow asked for the other's steps").isFalse();
        }
    }

    // ----- replies -----

    private static String identified(String kingdom, String className, String order, boolean revealsAddress) {
        return """
                {
                  "outcome": "IDENTIFIED",
                  "revealsAddress": %s,
                  "addressSeen": %s,
                  "kingdom": "%s",
                  "class": "%s",
                  "order": "%s",
                  "identifiedRank": "ORDER",
                  "commonName": "a thing",
                  "confidence": 0.9,
                  "evidence": "what it looks like",
                  "routingNote": "Spiders are arachnids, not insects: eight legs, two body parts"
                }
                """.formatted(revealsAddress, revealsAddress ? "\"house number on the porch post\"" : "null",
                kingdom, className, order);
    }

    private static final String SPIDER = identified("Animalia", "Arachnida", "Araneae", false);
    private static final String BEE = identified("Animalia", "Insecta", "Hymenoptera", false);
    private static final String BIRD = identified("Animalia", "Aves", "Suliformes", false);
    private static final String SPIDER_AT_HOUSE = identified("Animalia", "Arachnida", "Araneae", true);
    private static final String NOT_FOUND = """
            { "outcome": "NOT_FOUND", "revealsAddress": false, "replyNote": "I see a daisy, but no spider." }
            """;

    // ----- staging -----

    /** The command over the test's graph; built on the first call, so after the receivers are handed over. */
    private IdentificationCommand command() {
        return nte.get(IdentificationCommand.class);
    }

    /** The command over the graph's other services with {@code budget} and {@code hierarchy}, which no graph lets a test replace. */
    private IdentificationCommand command(IdentificationBudget budget, EolHierarchyQuery hierarchy) {
        return new IdentificationCommandImpl(gates, budget, vision, hierarchy, store, receivers,
                nte.get(LibraryCommand.class));
    }

    /**
     * The command over a hierarchy whose {@code place} answers {@code place}: how a failing or invalid placement is
     * staged, since the real one gives neither. The releases stay real, and any other question of the taxa fails.
     */
    private IdentificationCommand commandPlacing(Supplier<EolPlacement> place) {
        EolHierarchyQuery.TaxonQuery taxa = (EolHierarchyQuery.TaxonQuery) Proxy.newProxyInstance(
                EolHierarchyQuery.class.getClassLoader(), new Class<?>[]{EolHierarchyQuery.TaxonQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("place")) {
                        return place.get();
                    }
                    throw new AssertionError("unexpected " + method.getName());
                });
        EolHierarchyQuery hierarchy = new EolHierarchyQuery() {
            @Override
            public TaxonQuery taxa() {
                return taxa;
            }

            @Override
            public SynonymQuery synonyms() {
                return eol.synonyms();
            }

            @Override
            public ReleaseQuery releases() {
                return eol.releases();
            }

            @Override
            public ReleaseStatusQuery releaseStatus() {
                return eol.releaseStatus();
            }
        };
        return command(nte.get(IdentificationBudget.class), hierarchy);
    }

    /** The graph's budget, except that a release fails: the one thing the usage domain's test data cannot stage. */
    private static final class ReleaseFailingBudget implements IdentificationBudget {
        private final IdentificationBudget delegate;
        private final List<NaturalistName> released = new ArrayList<>();

        ReleaseFailingBudget(IdentificationBudget delegate) {
            this.delegate = delegate;
        }

        @Override
        public void reserve(NaturalistName naturalist) {
            delegate.reserve(naturalist);
        }

        @Override
        public void release(NaturalistName naturalist) {
            released.add(naturalist);
            throw new IllegalStateException("usage store down");
        }

        @Override
        public void refused(NaturalistName naturalist) {
            delegate.refused(naturalist);
        }
    }

    /**
     * {@link Resilience#noOp()}, except that the pipeline's own rate limiter and bulkhead refuse while told to. Both
     * stage a moment of load, which a real limiter reaches only by concurrent calls.
     */
    private static final class GateResilience implements Resilience {
        private boolean rateExceeded;
        private boolean full;

        private void checkRate() {
            if (rateExceeded) {
                throw new RateLimitExceededException("rate", IdentificationCommandImpl.RATE_STRATEGY);
            }
        }

        private void checkRoom() {
            if (full) {
                throw new BulkheadFullException("full", IdentificationCommandImpl.RATE_STRATEGY);
            }
        }

        @Override
        public RateLimiter rateLimiter(String name) {
            if (!IdentificationCommandImpl.RATE_STRATEGY.equals(name)) {
                return Resilience.noOp().rateLimiter(name);
            }
            return new RateLimiter() {
                @Override
                public <T> T execute(Supplier<T> supplier) {
                    checkRate();
                    return supplier.get();
                }

                @Override
                public void execute(Runnable runnable) {
                    checkRate();
                    runnable.run();
                }

                @Override
                public RateLimiter forKey(String key) {
                    return this;
                }
            };
        }

        @Override
        public Bulkhead bulkhead(String name) {
            if (!IdentificationCommandImpl.RATE_STRATEGY.equals(name)) {
                return Resilience.noOp().bulkhead(name);
            }
            return new Bulkhead() {
                @Override
                public <T> T execute(Supplier<T> supplier) {
                    checkRoom();
                    return supplier.get();
                }

                @Override
                public void execute(Runnable runnable) {
                    checkRoom();
                    runnable.run();
                }
            };
        }

        @Override
        public Retry retry(String name) {
            return Resilience.noOp().retry(name);
        }

        @Override
        public Timeout timeout(String name) {
            return Resilience.noOp().timeout(name);
        }

        @Override
        public CircuitBreaker circuitBreaker(String name) {
            return Resilience.noOp().circuitBreaker(name);
        }

        @Override
        public Set<String> retryNames() {
            return Set.of();
        }

        @Override
        public Set<String> timeoutNames() {
            return Set.of();
        }

        @Override
        public Set<String> circuitBreakerNames() {
            return Set.of();
        }

        @Override
        public Set<String> bulkheadNames() {
            return Set.of(IdentificationCommandImpl.RATE_STRATEGY);
        }

        @Override
        public Set<String> rateLimiterNames() {
            return Set.of(IdentificationCommandImpl.RATE_STRATEGY);
        }
    }

    /** As before the first import: EOL holds no release. */
    private void noReleaseImported() {
        assertThat(nte.getNamed(EolHierarchyReleaseTestEntitySource.class).delete(Set.of(EolReleaseName.of("dh-3-2"))))
                .isEqualTo(1);
    }

    /** A release that holds none of the model's names: no taxon and no synonym. */
    private void noTaxaImported() {
        EolSynonymTestEntitySource synonyms = nte.getNamed(EolSynonymTestEntitySource.class);
        synonyms.delete(synonyms.entityStream().map(EolSynonym::name).collect(Collectors.toSet()));
        EolTaxonTestEntitySource taxa = nte.getNamed(EolTaxonTestEntitySource.class);
        taxa.delete(taxa.entityStream().map(EolTaxon::name).collect(Collectors.toSet()));
    }

    /** Leaves nothing of today's identifications for everyone. */
    private void exhaustTheDailyBudget() {
        UsageCounterTestEntitySource rules = nte.getNamed(UsageCounterTestEntitySource.class);
        UsageCounter daily = rules.entityStream()
                .filter(rule -> rule.scope() == UsageScope.GLOBAL && rule.windowKind() == WindowKind.CALENDAR_DAY)
                .findFirst().orElseThrow();
        rules.update(daily.withLimit(0));
    }

    // ----- what the services hold -----

    /** Where EOL's hierarchy puts an animal of this class and order. */
    private EolPlacement placed(String className, String order) {
        EolPlacement placement = eol.taxa().place(
                new EolProposedLineage("Animalia", className, order, null, null, null));
        assertThat(placement.placed().canonicalName()).isEqualTo(order);
        return placement;
    }

    /** Who was charged for an identification and not given it back. */
    private List<NaturalistName> charged() {
        return usageEvents("identification");
    }

    /** Who was refused one. */
    private List<NaturalistName> refusals() {
        return usageEvents("identification-refused");
    }

    private List<NaturalistName> usageEvents(String counter) {
        return nte.getNamed(UsageEventTestEntitySource.class).entityStream()
                .filter(event -> event.counterName().equals(UsageCounterName.of(counter)))
                .map(UsageEvent::naturalist)
                .toList();
    }

    private final List<NaturalistName> chargedWhenPrompted = new ArrayList<>();

    /** Charges one earlier identification, and notes who is charged just before the model is asked. */
    private void watchTheReservation() {
        nte.get(IdentificationBudget.class).reserve(PAT);
        arachnids.whenPrompted(() -> chargedWhenPrompted.addAll(charged()));
    }

    /** The identification was reserved before the model was asked, then given back, and only it: the earlier one stays. */
    private void assertReservedThenReleasedOnce() {
        assertThat(chargedWhenPrompted).as("the earlier identification and this one").containsExactly(PAT, PAT);
        assertThat(charged()).as("the earlier identification").containsExactly(PAT);
    }

    /** The violations of {@code IdentificationCommandImpl.<method>.<name>} at {@code level}. */
    private List<ObserverCount> violations(String methodAndName, Level level) {
        return violationsOf("IdentificationCommandImpl." + methodAndName, level);
    }

    /** The violations of {@code PageCataloguer.<method>.<name>} at {@code level}. */
    private List<ObserverCount> cataloguerViolations(String methodAndName, Level level) {
        return violationsOf("PageCataloguer." + methodAndName, level);
    }

    private List<ObserverCount> violationsOf(String observation, Level level) {
        return nte.counts().violations(observation).stream()
                .filter(count -> level.tagValue().equals(count.level()))
                .toList();
    }

    private IdentificationOutcome identify() {
        return identify("the spider");
    }

    private IdentificationOutcome identify(String target) {
        return identify(command(), target);
    }

    private static IdentificationOutcome identify(IdentificationCommand command, String target) {
        return command.identify(ImageUpload.of(ImageFixtures.decodableJpeg()), METADATA, PAT, target, null, null);
    }

    // ----- tests -----

    @Test
    void identify_spider_routedToArachnidReceiver_stagedPhotoDeleted() {
        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isTrue();
            // arachnids always carry the line: the common confusion
            assertThat(received.routingNote()).startsWith("Spiders are arachnids");
        });
        assertThat(arachnids.committed()).hasSize(1);
        assertThat(arachnids.committed().getFirst().answer().placement()).isEqualTo(placed("Arachnida", "Araneae"));
        assertThat(arachnids.committed().getFirst().answer().target()).isEqualTo("the spider");
        assertThat(insects.answers()).isEmpty();
        assertThat(store.held("identification")).isEmpty();
        assertThat(store.held("arachnids")).isEmpty();
        assertThat(store.calls()).containsExactly("requireStorable", "store identification", "delete identification");
        assertThat(charged()).containsExactly(PAT);
    }

    @Test
    void identify_received_carriesTheModelsIdentification() {
        String withRunnerUp = SPIDER.replace("\"confidence\": 0.9,", "\"confidence\": 0.9, \"alternatives\": "
                + "[{\"name\": \"Salticus scenicus\", \"commonName\": \"zebra jumper\", \"confidence\": 0.07}],");
        vision.answer(withRunnerUp);

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.identification().confidence()).isEqualTo(0.9);
            assertThat(received.identification().evidence()).isEqualTo("what it looks like");
            assertThat(received.identification().alternatives())
                    .containsExactly(new Identification.Candidate(ScientificName.of("Salticus scenicus"), "zebra jumper", 0.07));
        });
    }

    @Test
    void identify_insectRoutedQuietly_noRoutingNote() {
        vision.answer(BEE);

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received ->
                assertThat(received.routingNote()).isNull());
        assertThat(insects.committed()).hasSize(1);
    }

    @Test
    void identify_classDisagrees_routingNoteShown() {
        // EOL places the order among the insects, whose receiver shows the line only when the model and EOL disagree
        vision.answer(identified("Animalia", "Arachnida", "Hymenoptera", false));

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("insects");
            assertThat(received.routingNote()).startsWith("Spiders are arachnids");
        });
    }

    @Test
    void identify_revealsAddress_notKept_stagedPhotoDeleted_budgetSpent() {
        vision.answer(SPIDER_AT_HOUSE);

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.NotKept.class, notKept -> {
            assertThat(notKept.reason()).isEqualTo(IdentificationOutcome.Reason.REVEALS_ADDRESS);
            assertThat(notKept.addressSeen()).isEqualTo("house number on the porch post");
            assertThat(notKept.answer()).isNotNull();
            // the answer and EOL's placement are shown once, without the photo
            assertThat(notKept.placement()).isEqualTo(placed("Arachnida", "Araneae"));
        });
        assertThat(store.held("identification")).isEmpty();
        assertThat(store.calls()).doesNotContain("move identification arachnids");
        assertThat(arachnids.answers()).isEmpty();
        assertThat(charged()).containsExactly(PAT);
    }

    @Test
    void identify_notFound_notKept_budgetSpent() {
        vision.answer(NOT_FOUND);

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.NotKept.class, notKept -> {
            assertThat(notKept.reason()).isEqualTo(IdentificationOutcome.Reason.NOT_FOUND);
            assertThat(notKept.answer()).isNull();
            assertThat(notKept.modelNote()).isEqualTo("I see a daisy, but no spider.");
        });
        assertThat(store.held("identification")).isEmpty();
        assertThat(nte.getNamed(EolTaxonTestEntitySource.class).reads()).as("nothing to place").isZero();
        assertThat(charged()).containsExactly(PAT);
    }

    @Test
    void identify_bird_noReceiver_notKept() {
        vision.answer(BIRD);

        IdentificationOutcome outcome = identify("the bird");

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.NotKept.class, notKept -> {
            assertThat(notKept.reason()).isEqualTo(IdentificationOutcome.Reason.NO_RECEIVER);
            assertThat(notKept.placement()).isEqualTo(placed("Aves", "Suliformes"));
            assertThat(notKept.answer()).isNotNull();
        });
        assertThat(store.held("identification")).isEmpty();
        assertThat(charged()).containsExactly(PAT);
        assertThat(violations("identify.noReceiver", Level.INFO)).hasSize(1);
    }

    @Test
    void identify_noCurrentRelease_routesByAlias_checkedAgainstEolFalse() {
        noReleaseImported();

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isFalse();
        });
        assertThat(arachnids.committed().getFirst().answer().placement()).isNull();
        assertThat(violations("place.releaseImported", Level.WARN)).hasSize(1);
        assertThat(nte.getNamed(EolTaxonTestEntitySource.class).reads())
                .as("place is not asked when no release is imported").isZero();
    }

    @Test
    void identify_placeFails_routesByAlias_checkedAgainstEolFalse() {
        IdentificationOutcome outcome = identify(commandPlacing(() -> {
            throw new IllegalStateException("database down");
        }), "the spider");

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received ->
                assertThat(received.checkedAgainstEol()).isFalse());
        assertThat(arachnids.committed()).hasSize(1);
    }

    @Test
    void identify_eolCouldNotPlace_routesByAlias_checkedAgainstEolFalse() {
        noTaxaImported();

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isFalse();
        });
        assertThat(arachnids.committed().getFirst().answer().placement()).isNull();
        assertThat(violations("decide.eolPlaced", Level.INFO)).hasSize(1);
    }

    @Test
    void identify_invalidPlacement_counted_routesByAlias_checkedAgainstEolFalse() {
        // a taxon placed with no lineage breaks EolPlacement's placedIffLineage rule
        EolPlacement valid = placed("Arachnida", "Araneae");
        EolPlacement broken = new EolPlacement(valid.placed(), null, List.of(), valid.release());

        IdentificationOutcome outcome = identify(commandPlacing(() -> broken), "the spider");

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isFalse();
        });
        assertThat(arachnids.committed().getFirst().answer().placement()).isNull();
        assertThat(violations("decide.placement.placedIffLineage", Level.WARN)).hasSize(1);
    }

    @Test
    void identify_unplaceableWithRelease_refused_photoDeleted() {
        // EOL places it among the birds, but the model called it an arachnid: they disagree on what it is
        vision.answer(identified("Animalia", "Arachnida", "Suliformes", false));

        assertThatThrownBy(this::identify)
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.UNPLACEABLE));

        assertThat(store.held("identification")).isEmpty();
        assertThat(arachnids.answers()).isEmpty();
        assertThat(charged()).containsExactly(PAT);
        assertThat(violations("identify.placeable", Level.ERROR)).hasSize(1);
    }

    @Test
    void identify_receiverCommitFails_deletesStagedPhoto() {
        IllegalStateException transactionFailed = new IllegalStateException("transaction failed");
        arachnids.returnCitations(fact("eol-araneae-a", "A"));
        arachnids.failCommit(transactionFailed);

        assertThatThrownBy(this::identify)
                .isSameAs(transactionFailed);

        assertThat(store.held("arachnids")).isEmpty();
        assertThat(store.held("identification")).isEmpty();
        assertThat(store.calls()).containsExactly("requireStorable", "store identification", "delete identification");
        assertThat(charged()).as("the model replied: a commit failure keeps the charge").containsExactly(PAT);
        assertThat(cited()).as("no rank was saved, so nothing is cited for it").isEmpty();
        assertThat(attributions()).isZero();
    }

    @Test
    void identify_returnedCitations_areWrittenForTheirRanks() {
        arachnids.returnCitations(fact("eol-araneae-a", "A"), fact("eol-araneae-b", "B"));

        identify();

        assertThat(names(cited())).containsExactly("eol-araneae-a", "eol-araneae-b");
        assertThat(cited()).allSatisfy(association -> {
            assertThat(association.subject()).isEqualTo(arachnids.ref());
            assertThat(association.note()).isEqualTo("a note");
        });
    }

    @Test
    void identify_aCitationThatBreaksItsRules_theOthersAreWritten_andTheRankStands() {
        arachnids.returnCitations(fact("eol-araneae-a", ""), fact("eol-araneae-b", "B"));

        assertThat(identify()).isInstanceOf(IdentificationOutcome.Received.class);

        assertThat(names(cited())).containsExactly("eol-araneae-b");
        assertThat(cataloguerViolations("attribute.citation.source.title", Level.WARN)).hasSize(1);
        assertThat(store.held("identification")).isEmpty();
    }

    @Test
    void identify_aMissingCitation_theOthersAreWritten_andTheRankStands() {
        arachnids.returnCitations(null, fact("eol-araneae-b", "B"));

        assertThat(identify()).isInstanceOf(IdentificationOutcome.Received.class);

        assertThat(names(cited())).containsExactly("eol-araneae-b");
        assertThat(cataloguerViolations("observed.catalogued.citations", Level.WARN)).hasSize(1);
        assertThat(cataloguerViolations("attribute.citation", Level.WARN)).hasSize(1);
    }

    @Test
    void identify_nullCitations_countedAndTheRankStands() {
        arachnids.returnNullCitations();

        assertThat(identify()).isInstanceOfSatisfying(IdentificationOutcome.Received.class,
                received -> assertThat(received.landing()).isEqualTo(arachnids.ref()));

        assertThat(cited()).isEmpty();
        assertThat(cataloguerViolations("observed.catalogued.citations", Level.WARN)).hasSize(1);
    }

    @Test
    void identify_nothingReturnedByCommit_countedAndNothingCited() {
        arachnids.returnNothing();

        assertThat(identify()).isInstanceOf(IdentificationOutcome.Received.class);

        assertThat(cited()).isEmpty();
        assertThat(cataloguerViolations("observed.catalogued", Level.WARN)).hasSize(1);
    }

    @Test
    void identify_noRankReturnedByCommit_countedAndNothingCited() {
        arachnids.returnNoRank();

        assertThat(identify()).isInstanceOf(IdentificationOutcome.Received.class);

        assertThat(cited()).isEmpty();
        assertThat(cataloguerViolations("observed.catalogued.landed", Level.WARN)).hasSize(1);
    }

    @Test
    void identify_followUpOffered_secondTurnSent_replyPassedToPrepare() {
        arachnids.askFollowUp(RESOLVE_FEATURES);
        vision.answerFollowUp("{\"resolutions\": [\"reuse\"]}");

        identify();

        assertThat(vision.followUps()).containsExactly("{\"features\": []}");
        assertThat(arachnids.followUpReplies()).containsExactly("{\"resolutions\": [\"reuse\"]}");
    }

    @Test
    void identify_noFollowUp_prepareGetsNull() {
        identify();

        assertThat(vision.followUps()).isEmpty();
        assertThat(arachnids.followUpReplies()).containsExactly((String) null);
    }

    @Test
    void identify_rateLimited_refusedBeforeStore_noReservation() {
        gates.rateExceeded = true;

        assertThatThrownBy(this::identify)
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.RATE_LIMITED));

        assertThat(store.calls()).containsExactly("requireStorable");
        assertThat(charged()).isEmpty();
        assertThat(refusals()).containsExactly(PAT);
        assertThat(vision.receivedCalls()).isEmpty();
        assertThat(violations("identify.withinRate", Level.ERROR)).hasSize(1);
    }

    @Test
    void identify_bulkheadFull_refusedBeforeStore() {
        gates.full = true;

        assertThatThrownBy(this::identify)
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUSY));

        assertThat(store.calls()).containsExactly("requireStorable");
        assertThat(charged()).isEmpty();
        assertThat(refusals()).containsExactly(PAT);
        assertThat(violations("identify.notBusy", Level.ERROR)).hasSize(1);
    }

    @Test
    void identify_budgetRefused_stagedPhotoDeleted() {
        exhaustTheDailyBudget();

        assertThatThrownBy(this::identify)
                .isInstanceOfSatisfying(IdentificationRefused.class, refused -> {
                    assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUDGET_EXHAUSTED);
                    assertThat(refused.detail()).isEqualTo("DAILY");
                });

        assertThat(store.calls()).containsExactly("requireStorable", "store identification", "delete identification");
        assertThat(store.held("identification")).isEmpty();
        assertThat(charged()).isEmpty();
        assertThat(refusals()).containsExactly(PAT);
        assertThat(vision.receivedCalls()).isEmpty();
        assertThat(violations("identify.withinBudget", Level.ERROR)).hasSize(1);
    }

    @Test
    void identify_visionFails_stagedPhotoDeleted() {
        vision.unavailable();

        assertThatThrownBy(this::identify)
                .hasMessage(VisionServiceMock.UNAVAILABLE);

        assertThat(store.held("identification")).isEmpty();
    }

    @Test
    void visionFailureReleasesTheReservation() {
        vision.unavailable();
        watchTheReservation();

        assertThatThrownBy(this::identify)
                .hasMessage(VisionServiceMock.UNAVAILABLE);

        assertReservedThenReleasedOnce();
    }

    @Test
    void identify_aPhotoTheModelCannotRead_isRefusedInThisDomainsWords_andNothingIsKeptOrCharged() {
        vision.unreadable();
        watchTheReservation();

        assertThatThrownBy(this::identify)
                .isExactlyInstanceOf(UnreadablePhotoException.class)
                .hasCauseInstanceOf(UnreadableImageException.class);

        assertThat(store.held("identification")).isEmpty();
        assertReservedThenReleasedOnce();
    }

    @Test
    void aFailingReleaseIsSuppressedOnTheVisionFailure() {
        ReleaseFailingBudget budget = new ReleaseFailingBudget(nte.get(IdentificationBudget.class));
        vision.unavailable();

        assertThatThrownBy(() -> identify(command(budget, eol), "the spider"))
                .hasMessage(VisionServiceMock.UNAVAILABLE)
                .hasSuppressedException(new IllegalStateException("usage store down"));

        assertThat(budget.released).containsExactly(PAT);
        assertThat(store.held("identification")).isEmpty();
    }

    @Test
    void followUpFailureReleasesTheReservation() {
        arachnids.askFollowUp(RESOLVE_FEATURES);
        vision.followUpUnavailable();
        watchTheReservation();

        assertThatThrownBy(this::identify)
                .hasMessage(VisionServiceMock.FOLLOW_UP_UNAVAILABLE);

        assertReservedThenReleasedOnce();
        assertThat(arachnids.answers()).isEmpty();
        assertThat(store.held("identification")).isEmpty();
    }

    @Test
    void aFailingReleaseIsSuppressedOnTheFollowUpFailure() {
        arachnids.askFollowUp(RESOLVE_FEATURES);
        ReleaseFailingBudget budget = new ReleaseFailingBudget(nte.get(IdentificationBudget.class));
        vision.followUpUnavailable();

        assertThatThrownBy(() -> identify(command(budget, eol), "the spider"))
                .hasMessage(VisionServiceMock.FOLLOW_UP_UNAVAILABLE)
                .hasSuppressedException(new IllegalStateException("usage store down"));

        assertThat(budget.released).containsExactly(PAT);
        assertThat(store.held("identification")).isEmpty();
    }

    @Test
    void notKeptAnswerKeepsTheReservation() {
        vision.answer(NOT_FOUND);

        identify();

        assertThat(charged()).containsExactly(PAT);
    }

    @Test
    void identify_replyWithUnknownOutcome_refused_stagedPhotoDeleted() {
        vision.answer(SPIDER.replace("\"outcome\": \"IDENTIFIED\"", "\"outcome\": \"MAYBE\""));

        assertThatThrownBy(this::identify)
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("outcome");

        assertThat(violations("decide.reply.outcome", Level.ERROR)).hasSize(1);
        assertThat(store.held("identification")).isEmpty();
        assertThat(arachnids.answers()).isEmpty();
    }

    @Test
    void identify_oneVisionCallPerPhoto() {
        identify();

        assertThat(vision.receivedCalls()).hasSize(1);
    }

    @Test
    void identify_rejectsTargetOver200() {
        assertThatThrownBy(() -> identify("x".repeat(201)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("target");

        assertThat(store.calls()).isEmpty();
        assertThat(vision.receivedCalls()).isEmpty();
    }

    @Test
    void identify_targetOf200AfterTrimming_accepted() {
        IdentificationOutcome outcome = identify("  " + "x".repeat(200) + "  ");

        assertThat(outcome).isInstanceOf(IdentificationOutcome.Received.class);
    }

    @Test
    void identify_rejectsBlankTarget() {
        assertThatThrownBy(() -> identify("   "))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(store.calls()).isEmpty();
    }

    @Test
    void identify_receiverAlwaysExplains_routingLineShownWhenEolAgrees() {
        insects.alwaysExplain();
        vision.answer(BEE);

        IdentificationOutcome outcome = identify();

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received ->
                assertThat(received.routingNote()).startsWith("Spiders are arachnids"));
    }

    // ----- ported from the old insects identification command: the area, the strip, the store's refusals -----

    /** The cell Portland, Oregon (45.52, -122.68) snaps to. */
    private static final GridCell PORTLAND_CELL = GridCell.of(1092, -2945);

    private static final String PORTLAND_SENTENCE = "Photographed within 45.50–45.54°N, 122.71–122.67°W. "
            + "Treat this as the observation's location: rule out species whose known range does not include it.";

    /** A JPEG that walks as segments and carries an Exif fix at Portland and an orientation. */
    private static ImageUpload portlandUpload() {
        return ImageUpload.of(ImageFixtures.decodableJpeg(
                ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, 6, 45.52, -122.68)));
    }

    private IdentificationOutcome identifySpider(ImageUpload upload, ImageMetadata metadata, @Nullable String notes,
                                                 @Nullable GridCell area) {
        return command().identify(upload, metadata, PAT, "the spider", notes, area);
    }

    @Test
    void identify_sendsTheAreaSentence_andStrippedBytes_toVision() {
        identifySpider(portlandUpload(), new ImageMetadata("Sacramento Valley, CA", null), null, PORTLAND_CELL);

        assertThat(vision.receivedCalls().getLast().userPrompt())
                .contains("<location>Sacramento Valley, CA</location>")
                .endsWith(PORTLAND_SENTENCE);
        assertThat(vision.receivedCalls().getLast().systemPrompt())
                .as("the instructions hold nothing the naturalist typed")
                .doesNotContain("the spider", "Sacramento");
        assertThat(ImageUpload.of(vision.receivedCalls().getLast().image().bytes()).gps()).isEmpty();
    }

    @Test
    void identify_handsTheReceiverTheArea_andKeepsTypedLocationSeparate() {
        identifySpider(portlandUpload(), new ImageMetadata("Sacramento Valley, CA", null), null, PORTLAND_CELL);

        PlacedAnswer placed = arachnids.answers().getFirst();
        assertThat(placed.area()).isEqualTo(PORTLAND_CELL);
        assertThat(placed.location()).isEqualTo("Sacramento Valley, CA");
    }

    @Test
    void identify_claimedAreaWinsOverExif() {
        GridCell claimed = GridCell.of(1000, -2000);

        identifySpider(portlandUpload(), new ImageMetadata(null, null), null, claimed);

        assertThat(arachnids.answers().getFirst().area()).isEqualTo(claimed);
    }

    @Test
    void identify_nullArea_derivesTheCellFromExif() {
        identifySpider(portlandUpload(), new ImageMetadata(null, null), null, null);

        assertThat(arachnids.answers().getFirst().area()).isEqualTo(PORTLAND_CELL);
        assertThat(vision.receivedCalls().getLast().userPrompt())
                .doesNotContain("<location>")
                .endsWith(PORTLAND_SENTENCE);
    }

    @Test
    void identify_nullArea_andNoGps_leavesAreaNull_andContextAsTyped() {
        identifySpider(ImageUpload.of(ImageFixtures.decodableJpeg()), new ImageMetadata("Sacramento Valley, CA", null),
                null, null);

        PlacedAnswer placed = arachnids.answers().getFirst();
        assertThat(placed.area()).isNull();
        assertThat(placed.location()).isEqualTo("Sacramento Valley, CA");
        assertThat(vision.receivedCalls().getLast().userPrompt())
                .endsWith("<location>Sacramento Valley, CA</location>\n</naturalist_input>");
    }

    @Test
    void identify_stagedImageCarriesNoMetadata() {
        identifySpider(portlandUpload(), new ImageMetadata(null, null), null, null);

        ImageUpload staged = store.uploads().getFirst();
        assertThat(staged.gps()).isEmpty();
        assertThat(staged.bytes()).isEqualTo(portlandUpload().withoutMetadata().bytes());
    }

    /**
     * An upload that sniffs as a JPEG but whose Exif {@code APP1} runs past the end strips to {@code SOI} alone, which
     * is no image: the identification is refused as an invalid upload before anything is stored or sent to vision.
     */
    @Test
    void identify_refusesAnUploadThatStripsToANonImage() {
        byte[] full = ImageFixtures.jpeg(ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68));
        ImageUpload upload = ImageUpload.of(Arrays.copyOf(full, 20));
        assertThat(upload.isValid()).isTrue();

        assertThatThrownBy(() -> identifySpider(upload, new ImageMetadata("Sacramento Valley, CA", null), null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(vision.receivedCalls()).as("vision is never called").isEmpty();
        assertThat(store.calls()).as("nothing is stored").isEmpty();
    }

    @Test
    void identify_refusesAClaimedAreaOffTheLattice() {
        assertThatThrownBy(() -> identifySpider(portlandUpload(), new ImageMetadata(null, null), null,
                GridCell.of(2160, 0)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(vision.receivedCalls()).as("vision is never called").isEmpty();
        assertThat(store.calls()).as("nothing is stored").isEmpty();
    }

    @Test
    void identify_notesOverMaxLength_isRefusedBeforeVisionAndStoresNothing() {
        String tooLong = "a".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1);

        assertThatThrownBy(() -> identifySpider(ImageUpload.of(ImageFixtures.decodableJpeg()), METADATA, tooLong, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("notes");

        assertThat(vision.receivedCalls()).as("vision is never called").isEmpty();
        assertThat(store.calls()).as("nothing is stored").isEmpty();
        assertThat(charged()).isEmpty();
    }

    @Test
    void identify_refusesAnUnstorablePhotoBeforeChargingTheBudget() {
        // a PNG whose header declares 50000x50000: a valid ImageUpload the store cannot use
        ImageUpload bomb = ImageUpload.of(pngDeclaring(50_000, 50_000));

        assertThatThrownBy(() -> identifySpider(bomb, METADATA, null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(charged()).as("the budget is never charged").isEmpty();
        assertThat(vision.receivedCalls()).as("vision is never called").isEmpty();
        assertThat(store.files()).as("nothing is stored").isEmpty();
    }

    /**
     * A PNG whose header reads but whose body does not decode passes the header-only {@code requireStorable} and is
     * refused by the store itself. The store runs before the budget, so the refused photo costs no identification: no
     * reservation, no usage event, no vision call and no file left behind.
     */
    @Test
    void identify_refusesAPhotoWhoseBodyDoesNotDecodeBeforeChargingTheBudget() {
        ImageUpload corrupt = ImageUpload.of(ImageFixtures.corruptBodyPng());

        assertThatThrownBy(() -> identifySpider(corrupt, METADATA, null, null))
                .isInstanceOf(ImageRefusedException.class);

        assertThat(charged()).as("the budget is never charged").isEmpty();
        assertThat(refusals()).as("no usage event is written").isEmpty();
        assertThat(vision.receivedCalls()).as("vision is never called").isEmpty();
        assertThat(store.files()).as("nothing is stored").isEmpty();
    }

    /**
     * An image store with no write permit free refuses the store; the identification is refused {@code BUSY}, like a
     * full vision bulkhead, and the budget is never charged, vision never runs and nothing is stored.
     */
    @Test
    void identify_fullStoreWriteBulkhead_refusesBusyBeforeChargingTheBudget() {
        store.failStores(new BulkheadFullException("full", "image.store.write"));

        assertThatThrownBy(this::identify)
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUSY));

        assertThat(charged()).as("the budget is never charged").isEmpty();
        assertThat(vision.receivedCalls()).as("vision is never called").isEmpty();
        assertThat(store.files()).as("nothing is stored").isEmpty();
    }

    /**
     * Every refusal -- rate, bulkhead, budget -- tells the budget seam who was refused (the usage domain keeps one
     * {@code identification-refused} row for client relations) and is counted at ERROR (J2). A permitted
     * identification records no refusal.
     */
    @Test
    void identify_eachRefusal_recordsTheNaturalist() {
        identify();
        assertThat(refusals()).as("a permitted identification records no refusal").isEmpty();

        gates.rateExceeded = true;
        assertThatThrownBy(this::identify).isInstanceOf(IdentificationRefused.class);
        gates.rateExceeded = false;
        gates.full = true;
        assertThatThrownBy(this::identify).isInstanceOf(IdentificationRefused.class);
        gates.full = false;
        exhaustTheDailyBudget();
        assertThatThrownBy(this::identify).isInstanceOf(IdentificationRefused.class);

        assertThat(refusals()).containsExactly(PAT, PAT, PAT);
        for (String check : List.of("withinRate", "notBusy", "withinBudget")) {
            assertThat(violations("identify." + check, Level.ERROR)).as(check).hasSize(1);
        }
    }

    /** A PNG whose IHDR declares {@code width x height} and whose IDAT is a stub: never decodable. */
    private static byte[] pngDeclaring(int width, int height) {
        byte[] ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height).put((byte) 8).put((byte) 2)
                .put((byte) 0).put((byte) 0).put((byte) 0).array();
        return ImageFixtures.png(ImageFixtures.chunk("IHDR", ihdr),
                ImageFixtures.chunk("IDAT", new byte[]{0x78, (byte) 0x9C, 0x03, 0x00, 0x00, 0x00, 0x00, 0x01}),
                ImageFixtures.chunk("IEND", new byte[0]));
    }

    // ----- cataloguing from an EOL page -----

    private static final String CORRECTION_NOTE = "Cited by a correction";
    private static final String BUGGUIDE = "https://bugguide.net/node/view/1838146";
    private static final String INATURALIST = "https://www.inaturalist.org/taxa/129513";

    /** What the library holds for the ranks these receivers land on, or by a correction, in the order written. */
    private List<CitationAssociation> cited() {
        List<EntityRef> landings = List.of(insects.ref(), arachnids.ref(), plants.ref());
        return nte.getNamed(CitationAssociationTestEntitySource.class).entityStream()
                .filter(association -> !seededCitations.contains(association.id()))
                .filter(a -> landings.contains(a.subject()) || CORRECTION_NOTE.equals(a.note()))
                .sorted(Comparator.comparing((CitationAssociation a) -> a.id().toString()))
                .toList();
    }

    /** How many attributions the library was asked for: its transaction looks each citation up once. */
    private int attributions() {
        return nte.getNamed(CitationTestEntitySource.class).reads();
    }

    /** A citation for the rank the arachnids' receiver lands on; the library refuses a blank {@code title}. */
    private RankCitation fact(String name, String title) {
        return fact(arachnids, name, title);
    }

    private static RankCitation fact(IdentificationReceiverMock receiver, String name, String title) {
        return new RankCitation(receiver.ref(), Eol.citation(CitationName.of(name), EolPageId.of("1253632"), title,
                null, null, null), "a note");
    }

    private static List<String> names(List<CitationAssociation> associations) {
        return associations.stream().map(a -> NamedValues.value(a.citationName())).toList();
    }

    private OnlineSource onlineSource(CitationAssociation association) {
        return (OnlineSource) nte.getNamed(CitationTestEntitySource.class).getByName(association.citationName())
                .orElseThrow();
    }

    private static CorrectionLinks links(String page) {
        return CorrectionLinks.parse("https://eol.org/pages/" + page + "\n" + BUGGUIDE + "\n" + INATURALIST);
    }

    private static String sha256Prefix(String url) throws NoSuchAlgorithmException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest).substring(0, 8);
    }

    private static IdentificationRefused.Reason refusal(Runnable call) {
        try {
            call.run();
        } catch (IdentificationRefused refused) {
            return refused.reason();
        }
        throw new AssertionError("not refused");
    }

    @Test
    void newPage_withVision_createsChargesOnceAndCites() throws NoSuchAlgorithmException {
        EntityRef landed = command().catalogue(PAT, links("985049"), true);

        assertThat(landed.domain().value()).isEqualTo("insects");
        assertThat(landed.name()).isEqualTo(InsectSpeciesName.of("polistes-aurifer"));
        assertThat(charged()).as("charged exactly once, before the one description call").containsExactly(PAT);
        assertThat(insects.modelCalls()).isEqualTo(1);
        EolPageId pageId = EolPageId.of("985049");
        assertThat(insects.pages()).singleElement().satisfies(page -> {
            assertThat(page.naturalist()).isEqualTo(PAT);
            assertThat(page.placement().placed()).isEqualTo(eol.taxa().byPageId(pageId).orElseThrow());
            assertThat(page.placement().placed().canonicalName()).isEqualTo("Polistes aurifer");
            assertThat(page.placement().lineage()).isEqualTo(eol.taxa().lineage(pageId).orElseThrow());
            assertThat(page.placement().release()).isEqualTo(EolReleaseName.of("dh-3-2"));
        });
        assertThat(insects.committed()).hasSize(1);
        assertThat(arachnids.asked()).isEmpty();
        assertThat(vision.receivedCalls()).isEmpty();
        assertThat(store.calls()).isEmpty();

        assertThat(attributions()).as("each link is attributed once").isEqualTo(3);
        List<CitationAssociation> cited = cited();
        assertThat(cited).hasSize(3).allSatisfy(association -> {
            assertThat(association.subject()).isEqualTo(landed);
            assertThat(association.note()).isEqualTo(CORRECTION_NOTE);
        });
        assertThat(names(cited)).containsExactly(
                "eol-polistes-aurifer",
                "bugguide-net-polistes-aurifer-" + sha256Prefix(BUGGUIDE),
                "inaturalist-org-polistes-aurifer-" + sha256Prefix(INATURALIST));
        OnlineSource eolPage = onlineSource(cited.get(0));
        assertThat(eolPage.authorityReference().source()).isEqualTo(Eol.SOURCE);
        assertThat(eolPage.authorityReference().url()).isEqualTo(Eol.deepLink(pageId));
        OnlineSource bugguide = onlineSource(cited.get(1));
        assertThat(bugguide.authorityReference().source().id()).isEqualTo("bugguide-net");
        assertThat(bugguide.authorityReference().source().displayName()).isEqualTo("bugguide.net");
        assertThat(bugguide.authorityReference().url()).isEqualTo(WebAddress.of(BUGGUIDE));
        OnlineSource inaturalist = onlineSource(cited.get(2));
        assertThat(inaturalist.authorityReference().source().id()).isEqualTo("inaturalist-org");
        assertThat(inaturalist.authorityReference().source().displayName()).isEqualTo("inaturalist.org");
    }

    @Test
    void newPage_returnedCitations_areWrittenBeforeThePageAndTheLinks() throws NoSuchAlgorithmException {
        insects.returnCitations(fact(insects, "eol-fact-polistes-aurifer", "A fact"));

        command().catalogue(PAT, links("985049"), true);

        assertThat(names(cited())).containsExactly(
                "eol-fact-polistes-aurifer",
                "eol-polistes-aurifer",
                "bugguide-net-polistes-aurifer-" + sha256Prefix(BUGGUIDE),
                "inaturalist-org-polistes-aurifer-" + sha256Prefix(INATURALIST));
    }

    @Test
    void newPage_nullCitations_countedAndTheLinksAreStillCited() {
        insects.returnNullCitations();

        assertThat(command().catalogue(PAT, links("985049"), true)).isEqualTo(insects.ref());

        assertThat(cited()).hasSize(3);
        assertThat(cataloguerViolations("observed.catalogued.citations", Level.WARN)).hasSize(1);
    }

    @Test
    void newPage_nothingReturnedByCommit_countedAndNothingCitedNotEvenTheLinks() {
        insects.returnNothing();

        command().catalogue(PAT, links("985049"), true);

        assertThat(cited()).isEmpty();
        assertThat(cataloguerViolations("observed.catalogued", Level.WARN)).hasSize(1);
        assertThat(cataloguerViolations("linkCitations.landed", Level.WARN)).hasSize(1);
    }

    @Test
    void newPage_noRankReturnedByCommit_countedAndNothingCited() {
        insects.returnNoRank();

        command().catalogue(PAT, links("985049"), true);

        assertThat(cited()).isEmpty();
        assertThat(cataloguerViolations("observed.catalogued.landed", Level.WARN)).hasSize(1);
        assertThat(cataloguerViolations("linkCitations.landed", Level.WARN)).hasSize(1);
    }

    @Test
    void newPage_withoutVision_refusedNothingWritten() {
        IdentificationCommand command = command();

        assertThat(refusal(() -> command.catalogue(PAT, links("985049"), false)))
                .isEqualTo(IdentificationRefused.Reason.NEEDS_VISION);
        assertThat(violations("catalogue.visionEntitled", Level.ERROR)).hasSize(1);
        assertThat(charged()).isEmpty();
        assertThat(insects.pages()).isEmpty();
        assertThat(insects.committed()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    @Test
    void cataloguedPage_withoutVision_citesAndChargesNothing() {
        insects.hold();

        EntityRef landed = command().catalogue(PAT, links("985049"), false);

        assertThat(landed).isEqualTo(insects.ref());
        assertThat(charged()).isEmpty();
        assertThat(insects.pages()).isEmpty();
        assertThat(insects.committed()).isEmpty();
        assertThat(cited()).hasSize(3)
                .allSatisfy(attribution -> assertThat(attribution.subject()).isEqualTo(landed));
    }

    @Test
    void samePageTwice_chargesOnce() {
        IdentificationCommand command = command();

        EntityRef first = command.catalogue(PAT, links("985049"), true);
        // a note that only the second attribution puts back
        CitationAssociationTestEntitySource associations = nte.getNamed(CitationAssociationTestEntitySource.class);
        cited().forEach(association -> associations.update(association.withNote("edited since")));
        EntityRef second = command.catalogue(PAT, links("985049"), true);

        assertThat(second).isEqualTo(first);
        assertThat(charged()).containsExactly(PAT);
        assertThat(insects.pages()).hasSize(1);
        assertThat(insects.committed()).hasSize(1);
        assertThat(attributions()).as("the second correction attributes its links again").isEqualTo(6);
        assertThat(cited()).as("the library keeps each citation once, its note refreshed").hasSize(3)
                .allSatisfy(association -> assertThat(association.note()).isEqualTo(CORRECTION_NOTE));
    }

    @Test
    void unknownPage_refused() {
        assertThat(refusal(() -> command().catalogue(PAT, links("999999999"), true)))
                .isEqualTo(IdentificationRefused.Reason.UNKNOWN_PAGE);
        assertThat(cataloguerViolations("find.pageKnown", Level.ERROR)).hasSize(1);
        noReleaseImported();
        assertThat(refusal(() -> command().catalogue(PAT, links("985049"), true)))
                .as("no release imported: no page is known")
                .isEqualTo(IdentificationRefused.Reason.UNKNOWN_PAGE);
        assertThat(charged()).isEmpty();
        assertThat(insects.asked()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    @Test
    void unrankedPage_refused() {
        IdentificationCommand command = command();

        assertThat(refusal(() -> command.catalogue(PAT, links("698"), true)))
                .as("Vespoidea is a superfamily")
                .isEqualTo(IdentificationRefused.Reason.RANK_NOT_IDENTIFIABLE);
        assertThat(refusal(() -> command.catalogue(PAT, links("2913056"), true)))
                .as("Life has no rank")
                .isEqualTo(IdentificationRefused.Reason.RANK_NOT_IDENTIFIABLE);
        assertThat(cataloguerViolations("find.identifiableRank", Level.ERROR)).isNotEmpty();
        assertThat(insects.asked()).isEmpty();
        assertThat(charged()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    @Test
    void pageOutsideReceivers_refused() {
        assertThat(refusal(() -> command().catalogue(PAT, links("2911477"), true)))
                .as("Corallomyxa is an amoeba")
                .isEqualTo(IdentificationRefused.Reason.NO_RECEIVER);
        assertThat(cataloguerViolations("find.pageRoutable", Level.ERROR)).hasSize(1);
        assertThat(insects.asked()).isEmpty();
        assertThat(arachnids.asked()).isEmpty();
        assertThat(charged()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    @Test
    void budgetExhausted_refusedBeforeTheModelCall() {
        exhaustTheDailyBudget();

        IdentificationCommand command = command();
        assertThatThrownBy(() -> command.catalogue(PAT, links("31072"), true))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused -> {
                    assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUDGET_EXHAUSTED);
                    assertThat(refused.detail()).isEqualTo(LimitKind.DAILY.name());
                    assertThat(refused.resetAt()).isEqualTo(NEXT_MIDNIGHT);
                });
        assertThat(insects.modelCalls()).as("no text-generation call").isZero();
        assertThat(insects.pages()).isEmpty();
        assertThat(insects.committed()).isEmpty();
        assertThat(cited()).isEmpty();
        assertThat(refusals()).as("the refusal is recorded as a usage event").containsExactly(PAT);
        assertThat(violations("catalogue.withinBudget", Level.ERROR)).hasSize(1);
    }

    /**
     * A receiver refuses a page whose canonical name slugs to no catalogue name while asking whether it is catalogued
     * (its {@code pageName} rule, J4): the correction costs no budget, calls no model and cites nothing.
     */
    @Test
    void pageNameRefusedByCatalogued_chargesNothingAndCallsNoModel() {
        InvariantViolationException pageName = new InvariantViolationException("insects.catalogued.pageName",
                Set.of());
        insects.refuseCatalogued(pageName);

        assertThatThrownBy(() -> command().catalogue(PAT, links("985049"), true))
                .isSameAs(pageName);
        assertThat(charged()).as("nothing charged").isEmpty();
        assertThat(refusals()).as("no usage event").isEmpty();
        assertThat(insects.modelCalls()).as("no model call").isZero();
        assertThat(insects.pages()).isEmpty();
        assertThat(insects.committed()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    @Test
    void receiverRefusalBeforeTheModelCall_chargesNothing() {
        InvariantViolationException refusedOnData = new InvariantViolationException("insects.prepare", Set.of());
        insects.refusePage(refusedOnData);

        assertThatThrownBy(() -> command().catalogue(PAT, links("985049"), true))
                .isSameAs(refusedOnData);
        assertThat(charged()).as("nothing charged").isEmpty();
        assertThat(refusals()).as("no usage event").isEmpty();
        assertThat(insects.modelCalls()).isZero();
        assertThat(insects.committed()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    @Test
    void citationFailure_stillReturnsRank() {
        insects.citePageWithoutTitle();

        EntityRef landed = command().catalogue(PAT, links("985049"), true);

        assertThat(landed).isEqualTo(insects.ref());
        assertThat(insects.committed()).hasSize(1);
        assertThat(cataloguerViolations("attribute.citation.source.title", Level.WARN))
                .as("never sent to the library").hasSize(1);
        assertThat(cited()).as("the EOL page failed; the other two links are cited").hasSize(2);
    }

    @Test
    void citationTheLibraryRefuses_countedAndTheOthersAreStillWritten() {
        RuntimeException refusal = new IllegalStateException("the library refused it");
        IdentificationCommand command = new IdentificationCommandImpl(gates, nte.get(IdentificationBudget.class), vision,
                nte.get(EolHierarchyQuery.class), store, receivers, new FirstCitationRefused(nte.get(LibraryCommand.class),
                        refusal));

        EntityRef landed = command.catalogue(PAT, links("985049"), true);

        assertThat(landed).isEqualTo(insects.ref());
        assertThat(cataloguerViolations("attribute.citationAttribute", Level.ERROR)).hasSize(1);
        assertThat(cited()).as("the EOL page was refused; the other two links are cited").hasSize(2);
    }

    /** The real library, but for the first citation it is asked to attribute, which it refuses. */
    private static final class FirstCitationRefused implements LibraryCommand {

        private final LibraryCommand library;
        private final RuntimeException refusal;
        private boolean refused;

        private FirstCitationRefused(LibraryCommand library, RuntimeException refusal) {
            this.library = library;
            this.refusal = refusal;
        }

        @Override
        public CitationCommand citations() {
            return library.citations();
        }

        @Override
        public CitationAssociationCommand citationAssociations() {
            return library.citationAssociations();
        }

        @Override
        public ReferenceSiteCommand referenceSites() {
            return library.referenceSites();
        }

        @Override
        public void attributeCitation(CitationAttribution attribution) {
            if (!refused) {
                refused = true;
                throw refusal;
            }
            library.attributeCitation(attribution);
        }
    }

    @Test
    void citationNotBuilt_countedAsBuild_othersStillWritten() {
        insects.failPageCitation(new IllegalStateException("no page citation"));

        EntityRef landed = command().catalogue(PAT, links("985049"), true);

        assertThat(landed).isEqualTo(insects.ref());
        assertThat(cataloguerViolations("linkCitations.citationBuild", Level.ERROR)).hasSize(1);
        assertThat(cataloguerViolations("attribute.citationAttribute", Level.ERROR)).isEmpty();
        assertThat(cited()).as("the EOL page was not built; the other two links are cited").hasSize(2);
    }

    @Test
    void receiverRefusal_propagatesUnchanged() {
        InvariantViolationException refusedByReceiver = new InvariantViolationException("plants.prepare", Set.of());
        insects.failAfterModelCall(refusedByReceiver);

        assertThatThrownBy(() -> command().catalogue(PAT, links("985049"), true))
                .isSameAs(refusedByReceiver);
        assertThat(charged()).as("refused after the model call: the unit is spent").containsExactly(PAT);
        assertThat(insects.committed()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    @Test
    void pageCitation_isTheLandedReceiversOwnScheme() throws NoSuchAlgorithmException {
        arachnids.hold();

        EntityRef landed = command().catalogue(PAT, links("166"), false);

        assertThat(landed).isEqualTo(arachnids.ref());
        List<CitationAssociation> cited = cited();
        assertThat(cited).hasSize(3);
        assertThat(names(cited).getFirst())
                .as("plants and arachnids name an EOL page citation eol-<rank>-<page id>")
                .isEqualTo("eol-araneae-166");
        assertThat(names(cited).get(1)).isEqualTo("bugguide-net-araneae-" + sha256Prefix(BUGGUIDE));
        assertThat(insects.asked()).isEmpty();
    }
}
