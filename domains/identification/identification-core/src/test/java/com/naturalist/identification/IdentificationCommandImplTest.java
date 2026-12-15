package com.naturalist.identification;

import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolFinding;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;
import com.naturalist.usage.BudgetExceededException;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.usage.LimitKind;
import com.naturalist.vision.ImageMetadata;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.VisionExchange;
import com.naturalist.vision.VisionService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.observation.GridCell;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The pipeline over fakes of every port it calls. identification-core holds no repository, so there is no
 * traced read for the N+1 gate, and the test graph cannot inject the receivers' list: the command is built by
 * hand.
 */
class IdentificationCommandImplTest {

    private static final NaturalistName PAT = NaturalistName.of("pat");
    private static final ImageMetadata METADATA = new ImageMetadata("backyard, Redding CA", null);
    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);
    private static final EolReleaseName RELEASE = EolReleaseName.of("dh-3-2");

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
                  "descriptionPreschool": "p",
                  "descriptionElementary": "e",
                  "descriptionSecondary": "s",
                  "descriptionUniversity": "u",
                  "features": ["eight legs"],
                  "confidence": 0.9,
                  "evidence": "what it looks like",
                  "routingNote": "Spiders are arachnids, not insects: eight legs, two body parts"
                }
                """.formatted(revealsAddress, revealsAddress ? "\"house number on the porch post\"" : "null",
                kingdom, className, order);
    }

    private static final String SPIDER = identified("Animalia", "Arachnida", "Araneae", false);
    private static final String SPIDER_CALLED_INSECT = identified("Animalia", "Insecta", "Araneae", false);
    private static final String BIRD = identified("Animalia", "Aves", "Passeriformes", false);
    private static final String SPIDER_AT_HOUSE = identified("Animalia", "Arachnida", "Araneae", true);
    private static final String NOT_FOUND = """
            { "outcome": "NOT_FOUND", "revealsAddress": false }
            """;

    // ----- placements -----

    private static EolTaxon taxon(int id, String canonicalName) {
        return new EolTaxon(EolTaxonName.fromTaxonId("EOL-%012d".formatted(id)), null, canonicalName,
                canonicalName, null, null, EolPageId.of(String.valueOf(id)), null, PROVENANCE);
    }

    private static EolPlacement placedThrough(List<EolFinding> findings, String... canonicalNames) {
        List<EolTaxon> taxa = new ArrayList<EolTaxon>();
        for (int i = 0; i < canonicalNames.length; i++) {
            taxa.add(taxon(i + 1, canonicalNames[i]));
        }
        return new EolPlacement(taxa.getLast(), EolLineage.of(taxa), findings, RELEASE);
    }

    private static final EolPlacement SPIDER_PLACED = placedThrough(List.of(), "Animalia", "Arachnida", "Araneae");
    private static final EolPlacement BIRD_PLACED = placedThrough(List.of(), "Animalia", "Aves", "Passeriformes");
    private static final EolPlacement NOT_PLACED = new EolPlacement(null, null,
            List.of(new EolFinding(EolRank.of("order"), "Araneae", EolFinding.Kind.UNKNOWN, null)), RELEASE);

    // ----- fakes -----

    private record Domain(String value) implements DomainId {
    }

    /** A receiver that records what it was handed. */
    private static final class FakeReceiver implements IdentificationReceiver<PlacedAnswer> {
        private final String slug;
        private final String anchor;
        private final Set<String> aliases;
        private @Nullable FollowUpTurn followUp;
        private boolean alwaysExplain;
        private @Nullable RuntimeException commitFailure;
        private final List<PlacedAnswer> prepared = new ArrayList<PlacedAnswer>();
        private final List<@Nullable String> followUpReplies = new ArrayList<@Nullable String>();
        private final List<PlacedAnswer> committed = new ArrayList<PlacedAnswer>();

        FakeReceiver(String slug, String anchor, Set<String> aliases) {
            this.slug = slug;
            this.anchor = anchor;
            this.aliases = aliases;
        }

        @Override
        public DomainId domain() {
            return new Domain(slug);
        }

        @Override
        public String anchor() {
            return anchor;
        }

        @Override
        public Set<String> anchorAliases() {
            return aliases;
        }

        @Override
        public boolean alwaysExplainRouting() {
            return alwaysExplain;
        }

        @Override
        public String expertWord() {
            return slug + "-expert";
        }

        @Override
        public Optional<ReceiverExtras> extras() {
            return Optional.empty();
        }

        @Override
        public String space() {
            return slug;
        }

        @Override
        public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
            return Optional.ofNullable(followUp);
        }

        @Override
        public PlacedAnswer prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
            prepared.add(answer);
            followUpReplies.add(followUpReplyJson);
            return answer;
        }

        @Override
        public EntityRef commit(PlacedAnswer answer) {
            if (commitFailure != null) {
                throw commitFailure;
            }
            committed.add(answer);
            return new EntityRef(domain(), ArachnidOrderName.of("araneae"));
        }
    }

    /** An image store in memory: which files each space holds, and every call. */
    private static final class MemoryStore implements ImageStore {
        private final Map<String, List<FileName>> spaces = new LinkedHashMap<String, List<FileName>>();
        private final List<String> calls = new ArrayList<String>();
        private int stored;
        private boolean moveFailsHalfway;

        @Override
        public FileName store(String space, ImageUpload upload) {
            FileName name = FileName.of("photo-" + (++stored) + ".jpg");
            spaces.computeIfAbsent(space, s -> new ArrayList<FileName>()).add(name);
            calls.add("store " + space);
            return name;
        }

        @Override
        public Optional<StoredImage> read(String space, FileName name, ImageVariant variant) {
            return Optional.empty();
        }

        @Override
        public void requireStorable(ImageUpload upload) {
            calls.add("requireStorable");
        }

        @Override
        public void delete(String space, FileName name) {
            calls.add("delete " + space);
            spaces.getOrDefault(space, new ArrayList<FileName>()).remove(name);
        }

        @Override
        public void move(String fromSpace, String toSpace, FileName name) {
            calls.add("move " + fromSpace + " " + toSpace);
            if (moveFailsHalfway) {
                // the tile moved, the photo did not: the image is in both spaces
                spaces.computeIfAbsent(toSpace, s -> new ArrayList<FileName>()).add(name);
                throw new IllegalStateException("disk full");
            }
            spaces.get(fromSpace).remove(name);
            spaces.computeIfAbsent(toSpace, s -> new ArrayList<FileName>()).add(name);
        }

        List<FileName> in(String space) {
            return spaces.getOrDefault(space, List.of());
        }
    }

    /** A vision fake: one scripted reply, the follow-up reply, and how often each was asked. */
    private static final class ScriptedVision implements VisionService {
        private final String reply;
        private final AtomicInteger identifyCalls = new AtomicInteger();
        private final AtomicInteger respondCalls = new AtomicInteger();
        private final AtomicReference<String> sentToolResult = new AtomicReference<String>();
        private String followUpReply = "{\"resolutions\": []}";

        ScriptedVision(String reply) {
            this.reply = reply;
        }

        @Override
        public VisionExchange identify(com.naturalist.vision.Image image, ToolSchema tool, String systemPrompt) {
            identifyCalls.incrementAndGet();
            return new VisionExchange() {
                @Override
                public ToolResult result() {
                    return new ToolResult(tool.name(), reply);
                }

                @Override
                public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
                    respondCalls.incrementAndGet();
                    sentToolResult.set(toolResultJson);
                    return new VisionExchange() {
                        @Override
                        public ToolResult result() {
                            return new ToolResult(nextTool.name(), followUpReply);
                        }

                        @Override
                        public VisionExchange respond(String json, ToolSchema next) {
                            throw new AssertionError("no third turn");
                        }
                    };
                }
            };
        }
    }

    /** The EOL hierarchy: a current release or none, and what {@code place} answers. */
    private static EolHierarchyQuery eol(boolean released, Supplier<EolPlacement> place) {
        EolHierarchyQuery.TaxonQuery taxa = (EolHierarchyQuery.TaxonQuery) Proxy.newProxyInstance(
                EolHierarchyQuery.class.getClassLoader(), new Class<?>[]{EolHierarchyQuery.TaxonQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("place")) {
                        return place.get();
                    }
                    throw new AssertionError("unexpected " + method.getName());
                });
        EolHierarchyQuery.ReleaseQuery releases = (EolHierarchyQuery.ReleaseQuery) Proxy.newProxyInstance(
                EolHierarchyQuery.class.getClassLoader(), new Class<?>[]{EolHierarchyQuery.ReleaseQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("current")) {
                        return released ? Optional.of(new EolHierarchyRelease(RELEASE, "3.2", "1", "md5",
                                Instant.EPOCH, 1L, 0L)) : Optional.empty();
                    }
                    throw new AssertionError("unexpected " + method.getName());
                });
        return (EolHierarchyQuery) Proxy.newProxyInstance(EolHierarchyQuery.class.getClassLoader(),
                new Class<?>[]{EolHierarchyQuery.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "taxa" -> taxa;
                    case "releases" -> releases;
                    default -> throw new AssertionError("unexpected " + method.getName());
                });
    }

    private static EolHierarchyQuery placing(EolPlacement placement) {
        return eol(true, () -> placement);
    }

    /** A budget that counts reservations and refusals. */
    private static final class CountingBudget implements IdentificationBudget {
        private final AtomicInteger reserved = new AtomicInteger();
        private final AtomicInteger refused = new AtomicInteger();
        private boolean exhausted;

        @Override
        public void reserve(NaturalistName naturalist) {
            if (exhausted) {
                throw new BudgetExceededException(LimitKind.DAILY, Instant.EPOCH);
            }
            reserved.incrementAndGet();
        }

        @Override
        public void refused(NaturalistName naturalist) {
            refused.incrementAndGet();
        }
    }

    /** {@link Resilience#noOp()}, with the given rate limiter and bulkhead. */
    private record GateResilience(RateLimiter limiter, Bulkhead bulkhead) implements Resilience {

        static GateResilience open() {
            return new GateResilience(Resilience.noOp().rateLimiter(IdentificationCommandImpl.RATE_STRATEGY),
                    Resilience.noOp().bulkhead(IdentificationCommandImpl.RATE_STRATEGY));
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
        public Bulkhead bulkhead(String name) {
            return bulkhead;
        }

        @Override
        public RateLimiter rateLimiter(String name) {
            return limiter;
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

    private static final RateLimiter REJECTING_LIMITER = new RateLimiter() {
        @Override
        public <T> T execute(Supplier<T> supplier) {
            throw new RateLimitExceededException("rate", IdentificationCommandImpl.RATE_STRATEGY);
        }

        @Override
        public void execute(Runnable runnable) {
            throw new RateLimitExceededException("rate", IdentificationCommandImpl.RATE_STRATEGY);
        }

        @Override
        public RateLimiter forKey(String key) {
            return this;
        }
    };

    private static final Bulkhead FULL_BULKHEAD = new Bulkhead() {
        @Override
        public <T> T execute(Supplier<T> supplier) {
            throw new BulkheadFullException("full", IdentificationCommandImpl.RATE_STRATEGY);
        }

        @Override
        public void execute(Runnable runnable) {
            throw new BulkheadFullException("full", IdentificationCommandImpl.RATE_STRATEGY);
        }
    };

    // ----- the fixture -----

    private final FakeReceiver insects = new FakeReceiver("insects", "Insecta", Set.of("Insecta"));
    private final FakeReceiver arachnids = new FakeReceiver("arachnids", "Arachnida", Set.of("Arachnida"));
    private final FakeReceiver plants = new FakeReceiver("plants", "Archaeplastida", Set.of("Plantae", "Archaeplastida"));
    private final MemoryStore store = new MemoryStore();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    {
        arachnids.alwaysExplain = true;
    }

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    /** How often {@code IdentificationCommandImpl.<method>.<name>} was violated at {@code level}. */
    private double violations(String methodAndName, Level level) {
        return meters.find(MeterNames.CHECK)
                .tag(MeterNames.NAME, "IdentificationCommandImpl." + methodAndName)
                .tag(MeterNames.OUTCOME, MeterNames.VIOLATED)
                .tag(MeterNames.LEVEL, level.tagValue())
                .counters().stream()
                .mapToDouble(Counter::count)
                .sum();
    }
    private final CountingBudget budget = new CountingBudget();

    private IdentificationCommand command(Resilience resilience, VisionService vision, EolHierarchyQuery eol) {
        return new IdentificationCommandImpl(resilience, budget, vision, eol, store,
                List.of(insects, arachnids, plants));
    }

    private IdentificationCommand command(VisionService vision, EolHierarchyQuery eol) {
        return command(GateResilience.open(), vision, eol);
    }

    private static IdentificationOutcome identify(IdentificationCommand command) {
        return identify(command, "the spider");
    }

    private static IdentificationOutcome identify(IdentificationCommand command, String target) {
        return command.identify(ImageUpload.of(ImageFixtures.decodableJpeg()), METADATA, PAT, target, null, null);
    }

    // ----- tests -----

    @Test
    void identify_spider_routedToArachnidReceiver_photoMovedToItsSpace() {
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED)));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isTrue();
            // arachnids always carry the line: the common confusion
            assertThat(received.routingNote()).startsWith("Spiders are arachnids");
        });
        assertThat(arachnids.committed).hasSize(1);
        assertThat(arachnids.committed.getFirst().placement()).isEqualTo(SPIDER_PLACED);
        assertThat(arachnids.committed.getFirst().target()).isEqualTo("the spider");
        assertThat(insects.prepared).isEmpty();
        assertThat(store.in("identification")).isEmpty();
        assertThat(store.in("arachnids")).containsExactly(arachnids.committed.getFirst().storedFile());
        assertThat(store.calls).containsExactly("requireStorable", "store identification",
                "move identification arachnids");
        assertThat(budget.reserved).hasValue(1);
        assertThat(violations("identify.identified.arachnids", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void identify_insectRoutedQuietly_noRoutingNote() {
        String bee = identified("Animalia", "Insecta", "Hymenoptera", false);
        IdentificationOutcome outcome = identify(command(new ScriptedVision(bee),
                placing(placedThrough(List.of(), "Animalia", "Insecta", "Hymenoptera"))));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received ->
                assertThat(received.routingNote()).isNull());
        assertThat(insects.committed).hasSize(1);
    }

    @Test
    void identify_classDisagrees_routingNoteShown() {
        EolPlacement disagreeing = placedThrough(
                List.of(new EolFinding(EolRank.of("class"), "Insecta", EolFinding.Kind.DISAGREES, null)),
                "Animalia", "Insecta", "Hymenoptera");
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER_CALLED_INSECT), placing(disagreeing)));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received ->
                assertThat(received.routingNote()).startsWith("Spiders are arachnids"));
    }

    @Test
    void identify_revealsAddress_notKept_stagedPhotoDeleted_budgetSpent() {
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER_AT_HOUSE), placing(SPIDER_PLACED)));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.NotKept.class, notKept -> {
            assertThat(notKept.reason()).isEqualTo(IdentificationOutcome.Reason.REVEALS_ADDRESS);
            assertThat(notKept.addressSeen()).isEqualTo("house number on the porch post");
            assertThat(notKept.answer()).isNotNull();
            // the answer and EOL's placement are shown once, without the photo
            assertThat(notKept.placement()).isEqualTo(SPIDER_PLACED);
        });
        assertThat(store.in("identification")).isEmpty();
        assertThat(store.calls).doesNotContain("move identification arachnids");
        assertThat(arachnids.prepared).isEmpty();
        assertThat(budget.reserved).hasValue(1);
    }

    @Test
    void identify_notFound_notKept_budgetSpent() {
        IdentificationOutcome outcome = identify(command(new ScriptedVision(NOT_FOUND),
                eol(true, () -> {
                    throw new AssertionError("nothing to place");
                })));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.NotKept.class, notKept -> {
            assertThat(notKept.reason()).isEqualTo(IdentificationOutcome.Reason.NOT_FOUND);
            assertThat(notKept.answer()).isNull();
        });
        assertThat(store.in("identification")).isEmpty();
        assertThat(budget.reserved).hasValue(1);
    }

    @Test
    void identify_bird_noReceiver_notKept() {
        IdentificationOutcome outcome = identify(command(new ScriptedVision(BIRD), placing(BIRD_PLACED)), "the bird");

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.NotKept.class, notKept -> {
            assertThat(notKept.reason()).isEqualTo(IdentificationOutcome.Reason.NO_RECEIVER);
            assertThat(notKept.placement()).isEqualTo(BIRD_PLACED);
            assertThat(notKept.answer()).isNotNull();
        });
        assertThat(store.in("identification")).isEmpty();
        assertThat(budget.reserved).hasValue(1);
        assertThat(violations("identify.noReceiver", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void identify_noCurrentRelease_routesByAlias_checkedAgainstEolFalse() {
        // place must not be asked when no release is imported; an Error escapes every catch in the pipeline
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER), eol(false, () -> {
            throw new AssertionError("place asked with no release imported");
        })));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isFalse();
        });
        assertThat(arachnids.committed.getFirst().placement()).isNull();
        assertThat(violations("place.releaseImported", Level.WARN)).isEqualTo(1.0);
    }

    @Test
    void identify_placeFails_routesByAlias_checkedAgainstEolFalse() {
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER), eol(true, () -> {
            throw new IllegalStateException("database down");
        })));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received ->
                assertThat(received.checkedAgainstEol()).isFalse());
        assertThat(arachnids.committed).hasSize(1);
    }

    @Test
    void identify_eolCouldNotPlace_routesByAlias_checkedAgainstEolFalse() {
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER), placing(NOT_PLACED)));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isFalse();
        });
        assertThat(arachnids.committed.getFirst().placement()).isNull();
        assertThat(violations("decide.eolPlaced", Level.WARN)).isEqualTo(1.0);
    }

    @Test
    void identify_unplaceableWithRelease_refused_photoDeleted() {
        // EOL places it among the birds, but the model called it an arachnid: they disagree on what it is
        assertThatThrownBy(() -> identify(command(new ScriptedVision(SPIDER), placing(BIRD_PLACED))))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.UNPLACEABLE));

        assertThat(store.in("identification")).isEmpty();
        assertThat(arachnids.prepared).isEmpty();
        assertThat(budget.reserved).hasValue(1);
        assertThat(violations("identify.placeable", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void identify_receiverCommitFails_deletesMovedPhoto() {
        arachnids.commitFailure = new IllegalStateException("transaction failed");

        assertThatThrownBy(() -> identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED))))
                .isSameAs(arachnids.commitFailure);

        assertThat(store.in("arachnids")).isEmpty();
        assertThat(store.in("identification")).isEmpty();
        assertThat(store.calls).endsWith("move identification arachnids", "delete arachnids");
    }

    @Test
    void identify_followUpOffered_secondTurnSent_replyPassedToPrepare() {
        arachnids.followUp = new FollowUpTurn("{\"features\": []}",
                new FollowUpTurn.ToolSchemaText("resolve_features", "Resolve features", "{\"type\": \"object\"}"));
        ScriptedVision vision = new ScriptedVision(SPIDER);
        vision.followUpReply = "{\"resolutions\": [\"reuse\"]}";

        identify(command(vision, placing(SPIDER_PLACED)));

        assertThat(vision.respondCalls).hasValue(1);
        assertThat(vision.sentToolResult).hasValue("{\"features\": []}");
        assertThat(arachnids.followUpReplies).containsExactly("{\"resolutions\": [\"reuse\"]}");
    }

    @Test
    void identify_noFollowUp_prepareGetsNull() {
        ScriptedVision vision = new ScriptedVision(SPIDER);

        identify(command(vision, placing(SPIDER_PLACED)));

        assertThat(vision.respondCalls).hasValue(0);
        assertThat(arachnids.followUpReplies).containsExactly((String) null);
    }

    @Test
    void identify_rateLimited_refusedBeforeStore_noReservation() {
        ScriptedVision vision = new ScriptedVision(SPIDER);
        IdentificationCommand command = command(
                new GateResilience(REJECTING_LIMITER, Resilience.noOp().bulkhead("x")), vision, placing(SPIDER_PLACED));

        assertThatThrownBy(() -> identify(command))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.RATE_LIMITED));

        assertThat(store.calls).containsExactly("requireStorable");
        assertThat(budget.reserved).hasValue(0);
        assertThat(budget.refused).hasValue(1);
        assertThat(vision.identifyCalls).hasValue(0);
        assertThat(violations("identify.withinRate", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void identify_bulkheadFull_refusedBeforeStore() {
        ScriptedVision vision = new ScriptedVision(SPIDER);
        IdentificationCommand command = command(
                new GateResilience(Resilience.noOp().rateLimiter("x"), FULL_BULKHEAD), vision, placing(SPIDER_PLACED));

        assertThatThrownBy(() -> identify(command))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUSY));

        assertThat(store.calls).containsExactly("requireStorable");
        assertThat(budget.reserved).hasValue(0);
        assertThat(budget.refused).hasValue(1);
        assertThat(violations("identify.notBusy", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void identify_budgetRefused_stagedPhotoDeleted() {
        budget.exhausted = true;
        ScriptedVision vision = new ScriptedVision(SPIDER);

        assertThatThrownBy(() -> identify(command(vision, placing(SPIDER_PLACED))))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused -> {
                    assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUDGET_EXHAUSTED);
                    assertThat(refused.detail()).isEqualTo("DAILY");
                });

        assertThat(store.calls).containsExactly("requireStorable", "store identification", "delete identification");
        assertThat(store.in("identification")).isEmpty();
        assertThat(budget.refused).hasValue(1);
        assertThat(vision.identifyCalls).hasValue(0);
        assertThat(violations("identify.withinBudget", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void identify_visionFails_stagedPhotoDeleted() {
        VisionService failing = (image, tool, prompt) -> {
            throw new IllegalStateException("model unavailable");
        };

        assertThatThrownBy(() -> identify(command(failing, placing(SPIDER_PLACED))))
                .hasMessage("model unavailable");

        assertThat(store.in("identification")).isEmpty();
    }

    @Test
    void identify_oneVisionCallPerPhoto() {
        ScriptedVision vision = new ScriptedVision(SPIDER);

        identify(command(vision, placing(SPIDER_PLACED)));

        assertThat(vision.identifyCalls).hasValue(1);
    }

    @Test
    void identify_rejectsTargetOver200() {
        ScriptedVision vision = new ScriptedVision(SPIDER);

        assertThatThrownBy(() -> identify(command(vision, placing(SPIDER_PLACED)), "x".repeat(201)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("target");

        assertThat(store.calls).isEmpty();
        assertThat(vision.identifyCalls).hasValue(0);
    }

    @Test
    void identify_targetOf200AfterTrimming_accepted() {
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED)),
                "  " + "x".repeat(200) + "  ");

        assertThat(outcome).isInstanceOf(IdentificationOutcome.Received.class);
    }

    @Test
    void identify_rejectsBlankTarget() {
        assertThatThrownBy(() -> identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED)), "   "))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(store.calls).isEmpty();
    }

    @Test
    void identify_moveFailsHalfway_photoDeletedFromBothSpaces() {
        store.moveFailsHalfway = true;

        assertThatThrownBy(() -> identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED))))
                .hasMessage("disk full");

        assertThat(store.in("identification")).isEmpty();
        assertThat(store.in("arachnids")).isEmpty();
        assertThat(arachnids.prepared).isEmpty();
    }

    @Test
    void identify_receiverAlwaysExplains_routingLineShownWhenEolAgrees() {
        insects.alwaysExplain = true;
        String bee = identified("Animalia", "Insecta", "Hymenoptera", false);

        IdentificationOutcome outcome = identify(command(new ScriptedVision(bee),
                placing(placedThrough(List.of(), "Animalia", "Insecta", "Hymenoptera"))));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received ->
                assertThat(received.routingNote()).startsWith("Spiders are arachnids"));
    }

    @Test
    void locationContext_typedOnly_orNeither() {
        assertThat(IdentificationCommandImpl.locationContext(null, null)).isNull();
        assertThat(IdentificationCommandImpl.locationContext("Redding", null)).isEqualTo("Redding");
    }

    @Test
    void locationContext_area_namesTheCellAndAsksForRange() {
        GridCell portland = GridCell.of(1092, -2945);

        assertThat(IdentificationCommandImpl.locationContext("backyard", portland)).isEqualTo(
                "backyard Photographed within " + portland.describe()
                        + ". Treat this as the observation's location: rule out species whose known range does not include it.");
        assertThat(IdentificationCommandImpl.locationContext(null, portland)).startsWith("Photographed within 45.50");
    }
}
