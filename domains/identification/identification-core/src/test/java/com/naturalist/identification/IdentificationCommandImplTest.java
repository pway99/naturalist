package com.naturalist.identification;

import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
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
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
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
import com.naturalist.observation.Identification;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.vision.Image;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;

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
            { "outcome": "NOT_FOUND", "revealsAddress": false, "replyNote": "I see a daisy, but no spider." }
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
        public Optional<EntityRef> catalogued(EolPlacement placement) {
            return Optional.empty();
        }

        @Override
        public PlacedAnswer prepare(PagePlacement page, Runnable beforeModelCall) {
            throw new UnsupportedOperationException();
        }

        @Override
        public OnlineSource pageCitation(EntityRef landed, EolPlacement placement) {
            throw new UnsupportedOperationException();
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

    /** An image store in memory: which files each space holds, the bytes staged, and every call. */
    private static final class MemoryStore implements ImageStore {
        private final Map<String, List<FileName>> spaces = new LinkedHashMap<String, List<FileName>>();
        private final List<String> calls = new ArrayList<String>();
        private final List<ImageUpload> uploads = new ArrayList<ImageUpload>();
        private int stored;

        @Override
        public FileName store(String space, ImageUpload upload) {
            FileName name = FileName.of("photo-" + (++stored) + ".jpg");
            spaces.computeIfAbsent(space, s -> new ArrayList<FileName>()).add(name);
            calls.add("store " + space);
            uploads.add(upload);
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
            throw new AssertionError("the pipeline never moves a photo: it keeps names and ranks only");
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
        private @Nullable RuntimeException followUpFailure;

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
                    if (followUpFailure != null) {
                        throw followUpFailure;
                    }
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
        private final List<NaturalistName> releasedWho = new ArrayList<NaturalistName>();
        private boolean releaseFails;
        private final List<NaturalistName> refusedWho = new ArrayList<NaturalistName>();
        private boolean exhausted;

        @Override
        public void reserve(NaturalistName naturalist) {
            if (exhausted) {
                throw new BudgetExceededException(LimitKind.DAILY, Instant.EPOCH);
            }
            reserved.incrementAndGet();
        }

        @Override
        public void release(NaturalistName naturalist) {
            releasedWho.add(naturalist);
            if (releaseFails) {
                throw new IllegalStateException("usage store down");
            }
        }

        @Override
        public void refused(NaturalistName naturalist) {
            refused.incrementAndGet();
            refusedWho.add(naturalist);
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
    private final RecordingLibrary library = new RecordingLibrary();

    private IdentificationCommand command(Resilience resilience, VisionService vision, EolHierarchyQuery eol) {
        return command(resilience, vision, eol, store);
    }

    private IdentificationCommand command(Resilience resilience, VisionService vision, EolHierarchyQuery eol,
                                          ImageStore imageStore) {
        return new IdentificationCommandImpl(resilience, budget, vision, eol, imageStore,
                List.of(insects, arachnids, plants), library);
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
    void identify_spider_routedToArachnidReceiver_stagedPhotoDeleted() {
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
        assertThat(store.in("arachnids")).isEmpty();
        assertThat(store.calls).containsExactly("requireStorable", "store identification", "delete identification");
        assertThat(budget.reserved).hasValue(1);
    }

    @Test
    void identify_received_carriesTheModelsIdentification() {
        String withRunnerUp = SPIDER.replace("\"confidence\": 0.9,", "\"confidence\": 0.9, \"alternatives\": "
                + "[{\"name\": \"Salticus scenicus\", \"commonName\": \"zebra jumper\", \"confidence\": 0.07}],");
        IdentificationOutcome outcome = identify(command(new ScriptedVision(withRunnerUp), placing(SPIDER_PLACED)));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.identification().confidence()).isEqualTo(0.9);
            assertThat(received.identification().evidence()).isEqualTo("what it looks like");
            assertThat(received.identification().alternatives())
                    .containsExactly(new Identification.Candidate("Salticus scenicus", "zebra jumper", 0.07));
        });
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
            assertThat(notKept.modelNote()).isEqualTo("I see a daisy, but no spider.");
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
        assertThat(violations("decide.eolPlaced", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void identify_invalidPlacement_counted_routesByAlias_checkedAgainstEolFalse() {
        // a taxon placed with no lineage breaks EolPlacement's placedIffLineage rule
        EolPlacement broken = new EolPlacement(SPIDER_PLACED.placed(), null, List.of(), RELEASE);
        IdentificationOutcome outcome = identify(command(new ScriptedVision(SPIDER), placing(broken)));

        assertThat(outcome).isInstanceOfSatisfying(IdentificationOutcome.Received.class, received -> {
            assertThat(received.landing().domain().value()).isEqualTo("arachnids");
            assertThat(received.checkedAgainstEol()).isFalse();
        });
        assertThat(arachnids.committed.getFirst().placement()).isNull();
        assertThat(violations("decide.placement.placedIffLineage", Level.WARN)).isEqualTo(1.0);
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
    void identify_receiverCommitFails_deletesStagedPhoto() {
        arachnids.commitFailure = new IllegalStateException("transaction failed");

        assertThatThrownBy(() -> identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED))))
                .isSameAs(arachnids.commitFailure);

        assertThat(store.in("arachnids")).isEmpty();
        assertThat(store.in("identification")).isEmpty();
        assertThat(store.calls).containsExactly("requireStorable", "store identification", "delete identification");
        assertThat(budget.releasedWho).as("the model replied: a commit failure keeps the charge").isEmpty();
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
    void visionFailureReleasesTheReservation() {
        VisionService failing = (image, tool, prompt) -> {
            throw new IllegalStateException("model unavailable");
        };

        assertThatThrownBy(() -> identify(command(failing, placing(SPIDER_PLACED))))
                .hasMessage("model unavailable");

        assertThat(budget.reserved).hasValue(1);
        assertThat(budget.releasedWho).containsExactly(PAT);
    }

    @Test
    void aFailingReleaseIsSuppressedOnTheVisionFailure() {
        budget.releaseFails = true;
        VisionService failing = (image, tool, prompt) -> {
            throw new IllegalStateException("model unavailable");
        };

        assertThatThrownBy(() -> identify(command(failing, placing(SPIDER_PLACED))))
                .hasMessage("model unavailable")
                .hasSuppressedException(new IllegalStateException("usage store down"));

        assertThat(budget.releasedWho).containsExactly(PAT);
        assertThat(store.in("identification")).isEmpty();
    }

    @Test
    void followUpFailureReleasesTheReservation() {
        arachnids.followUp = new FollowUpTurn("{\"features\": []}",
                new FollowUpTurn.ToolSchemaText("resolve_features", "Resolve features", "{\"type\": \"object\"}"));
        ScriptedVision vision = new ScriptedVision(SPIDER);
        vision.followUpFailure = new IllegalStateException("second turn failed");

        assertThatThrownBy(() -> identify(command(vision, placing(SPIDER_PLACED))))
                .hasMessage("second turn failed");

        assertThat(budget.reserved).hasValue(1);
        assertThat(budget.releasedWho).containsExactly(PAT);
        assertThat(arachnids.prepared).isEmpty();
        assertThat(store.in("identification")).isEmpty();
    }

    @Test
    void aFailingReleaseIsSuppressedOnTheFollowUpFailure() {
        arachnids.followUp = new FollowUpTurn("{\"features\": []}",
                new FollowUpTurn.ToolSchemaText("resolve_features", "Resolve features", "{\"type\": \"object\"}"));
        budget.releaseFails = true;
        ScriptedVision vision = new ScriptedVision(SPIDER);
        vision.followUpFailure = new IllegalStateException("second turn failed");

        assertThatThrownBy(() -> identify(command(vision, placing(SPIDER_PLACED))))
                .hasMessage("second turn failed")
                .hasSuppressedException(new IllegalStateException("usage store down"));

        assertThat(budget.releasedWho).containsExactly(PAT);
        assertThat(store.in("identification")).isEmpty();
    }

    @Test
    void notKeptAnswerKeepsTheReservation() {
        identify(command(new ScriptedVision(NOT_FOUND), placing(SPIDER_PLACED)));

        assertThat(budget.reserved).hasValue(1);
        assertThat(budget.releasedWho).isEmpty();
    }

    @Test
    void identify_replyWithUnknownOutcome_refused_stagedPhotoDeleted() {
        String unknownOutcome = SPIDER.replace("\"outcome\": \"IDENTIFIED\"", "\"outcome\": \"MAYBE\"");

        assertThatThrownBy(() -> identify(command(new ScriptedVision(unknownOutcome), placing(SPIDER_PLACED))))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("outcome");

        assertThat(violations("decide.reply.outcome", Level.ERROR)).isEqualTo(1.0);
        assertThat(store.in("identification")).isEmpty();
        assertThat(arachnids.prepared).isEmpty();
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

    /** The spider reply, remembering the image vision was handed. */
    private static final class CapturingVision implements VisionService {
        private final ScriptedVision scripted = new ScriptedVision(SPIDER);
        private final AtomicReference<Image> seen = new AtomicReference<Image>();

        @Override
        public VisionExchange identify(Image image, ToolSchema tool, String systemPrompt) {
            seen.set(image);
            return scripted.identify(image, tool, systemPrompt);
        }
    }

    private final CapturingVision capturing = new CapturingVision();

    private IdentificationOutcome identifySpider(ImageUpload upload, ImageMetadata metadata, @Nullable String notes,
                                                 @Nullable GridCell area) {
        return command(capturing, placing(SPIDER_PLACED)).identify(upload, metadata, PAT, "the spider", notes, area);
    }

    @Test
    void identify_sendsTheAreaSentence_andStrippedBytes_toVision() {
        identifySpider(portlandUpload(), new ImageMetadata("Sacramento Valley, CA", null), null, PORTLAND_CELL);

        assertThat(capturing.seen.get().metadata().location()).isEqualTo("Sacramento Valley, CA " + PORTLAND_SENTENCE);
        assertThat(ImageUpload.of(capturing.seen.get().bytes()).gps()).isEmpty();
    }

    @Test
    void identify_handsTheReceiverTheArea_andKeepsTypedLocationSeparate() {
        identifySpider(portlandUpload(), new ImageMetadata("Sacramento Valley, CA", null), null, PORTLAND_CELL);

        PlacedAnswer placed = arachnids.prepared.getFirst();
        assertThat(placed.area()).isEqualTo(PORTLAND_CELL);
        assertThat(placed.location()).isEqualTo("Sacramento Valley, CA");
    }

    @Test
    void identify_claimedAreaWinsOverExif() {
        GridCell claimed = GridCell.of(1000, -2000);

        identifySpider(portlandUpload(), new ImageMetadata(null, null), null, claimed);

        assertThat(arachnids.prepared.getFirst().area()).isEqualTo(claimed);
    }

    @Test
    void identify_nullArea_derivesTheCellFromExif() {
        identifySpider(portlandUpload(), new ImageMetadata(null, null), null, null);

        assertThat(arachnids.prepared.getFirst().area()).isEqualTo(PORTLAND_CELL);
        assertThat(capturing.seen.get().metadata().location()).isEqualTo(PORTLAND_SENTENCE);
    }

    @Test
    void identify_nullArea_andNoGps_leavesAreaNull_andContextAsTyped() {
        identifySpider(ImageUpload.of(ImageFixtures.decodableJpeg()), new ImageMetadata("Sacramento Valley, CA", null),
                null, null);

        PlacedAnswer placed = arachnids.prepared.getFirst();
        assertThat(placed.area()).isNull();
        assertThat(placed.location()).isEqualTo("Sacramento Valley, CA");
        assertThat(capturing.seen.get().metadata().location()).isEqualTo("Sacramento Valley, CA");
    }

    @Test
    void identify_stagedImageCarriesNoMetadata() {
        command(GateResilience.open(), capturing, placing(SPIDER_PLACED), store)
                .identify(portlandUpload(), new ImageMetadata(null, null), PAT, "the spider", null, null);

        ImageUpload staged = store.uploads.getFirst();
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

        assertThat(capturing.seen.get()).as("vision is never called").isNull();
        assertThat(store.calls).as("nothing is stored").isEmpty();
    }

    @Test
    void identify_refusesAClaimedAreaOffTheLattice() {
        assertThatThrownBy(() -> identifySpider(portlandUpload(), new ImageMetadata(null, null), null,
                GridCell.of(2160, 0)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(capturing.seen.get()).as("vision is never called").isNull();
        assertThat(store.calls).as("nothing is stored").isEmpty();
    }

    @Test
    void identify_notesOverMaxLength_isRefusedBeforeVisionAndStoresNothing() {
        String tooLong = "a".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1);

        assertThatThrownBy(() -> identifySpider(ImageUpload.of(ImageFixtures.decodableJpeg()), METADATA, tooLong, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("notes");

        assertThat(capturing.seen.get()).as("vision is never called").isNull();
        assertThat(store.calls).as("nothing is stored").isEmpty();
        assertThat(budget.reserved).hasValue(0);
    }

    @Test
    void identify_refusesAnUnstorablePhotoBeforeChargingTheBudget(@TempDir Path imageRoot) throws IOException {
        // a PNG whose header declares 50000x50000: a valid ImageUpload the store cannot use
        ImageUpload bomb = ImageUpload.of(pngDeclaring(50_000, 50_000));
        FilesystemImageStore real = new FilesystemImageStore(imageRoot, Resilience.noOp());

        assertThatThrownBy(() -> command(GateResilience.open(), capturing, placing(SPIDER_PLACED), real)
                .identify(bomb, METADATA, PAT, "the spider", null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(budget.reserved).as("the budget is never charged").hasValue(0);
        assertThat(capturing.seen.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    /**
     * A PNG whose header reads but whose body does not decode passes the header-only {@code requireStorable} and is
     * refused by the store itself. The store runs before the budget, so the refused photo costs no identification: no
     * reservation, no usage event, no vision call and no file left behind.
     */
    @Test
    void identify_refusesAPhotoWhoseBodyDoesNotDecodeBeforeChargingTheBudget(@TempDir Path imageRoot) throws IOException {
        ImageUpload corrupt = ImageUpload.of(ImageFixtures.corruptBodyPng());
        FilesystemImageStore real = new FilesystemImageStore(imageRoot, Resilience.noOp());

        assertThatThrownBy(() -> command(GateResilience.open(), capturing, placing(SPIDER_PLACED), real)
                .identify(corrupt, METADATA, PAT, "the spider", null, null))
                .isInstanceOf(ImageRefusedException.class);

        assertThat(budget.reserved).as("the budget is never charged").hasValue(0);
        assertThat(budget.refused).as("no usage event is written").hasValue(0);
        assertThat(capturing.seen.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    /**
     * An image store with no write permit free refuses the store; the identification is refused {@code BUSY}, like a
     * full vision bulkhead, and the budget is never charged, vision never runs and nothing is stored.
     */
    @Test
    void identify_fullStoreWriteBulkhead_refusesBusyBeforeChargingTheBudget(@TempDir Path imageRoot) throws IOException {
        FilesystemImageStore busy = new FilesystemImageStore(imageRoot, rejectingStoreWrites());

        assertThatThrownBy(() -> command(GateResilience.open(), capturing, placing(SPIDER_PLACED), busy)
                .identify(ImageUpload.of(ImageFixtures.decodableJpeg()), METADATA, PAT, "the spider", null, null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUSY));

        assertThat(budget.reserved).as("the budget is never charged").hasValue(0);
        assertThat(capturing.seen.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    /**
     * Every refusal -- rate, bulkhead, budget -- tells the budget seam who was refused (the usage domain keeps one
     * {@code identification-refused} row for client relations) and is counted at ERROR (J2). A permitted
     * identification records no refusal.
     */
    @Test
    void identify_eachRefusal_recordsTheNaturalist() {
        identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED)));
        assertThat(budget.refusedWho).as("a permitted identification records no refusal").isEmpty();

        List<IdentificationCommand> refusing = List.of(
                command(new GateResilience(REJECTING_LIMITER, Resilience.noOp().bulkhead("x")),
                        new ScriptedVision(SPIDER), placing(SPIDER_PLACED)),
                command(new GateResilience(Resilience.noOp().rateLimiter("x"), FULL_BULKHEAD),
                        new ScriptedVision(SPIDER), placing(SPIDER_PLACED)));
        for (IdentificationCommand command : refusing) {
            assertThatThrownBy(() -> identify(command)).isInstanceOf(IdentificationRefused.class);
        }
        budget.exhausted = true;
        assertThatThrownBy(() -> identify(command(new ScriptedVision(SPIDER), placing(SPIDER_PLACED))))
                .isInstanceOf(IdentificationRefused.class);

        assertThat(budget.refusedWho).containsExactly(PAT, PAT, PAT);
        for (String check : List.of("withinRate", "notBusy", "withinBudget")) {
            assertThat(violations("identify." + check, Level.ERROR)).as(check).isEqualTo(1.0);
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

    /**
     * {@link Resilience#noOp()} for every primitive except the store's {@code image.store.write} bulkhead, which always
     * refuses with {@link BulkheadFullException}: an image store with no write permit free.
     */
    private static Resilience rejectingStoreWrites() {
        Resilience noOp = Resilience.noOp();
        String strategy = FilesystemImageStore.WRITE_STRATEGY;
        Bulkhead refusing = new Bulkhead() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                throw new BulkheadFullException("Bulkhead full for strategy '" + strategy + "'", strategy);
            }

            @Override
            public void execute(Runnable runnable) {
                throw new BulkheadFullException("Bulkhead full for strategy '" + strategy + "'", strategy);
            }
        };
        return (Resilience) Proxy.newProxyInstance(Resilience.class.getClassLoader(), new Class<?>[]{Resilience.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("bulkhead") && strategy.equals(args[0])) {
                        return refusing;
                    }
                    try {
                        return method.invoke(noOp, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private static List<Path> filesUnder(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    // ----- cataloguing from an EOL page -----

    private static final String CORRECTION_NOTE = "Cited by a naturalist's correction";
    private static final String BUGGUIDE = "https://bugguide.net/node/view/1838146";
    private static final String INATURALIST = "https://www.inaturalist.org/taxa/129513";

    /** A rank of EOL's seed slice, with its real page id, rank and taxon id. */
    private static EolTaxon page(String taxonId, @Nullable EolTaxon parent, String canonicalName,
                                 @Nullable String rank, @Nullable String pageId) {
        return new EolTaxon(EolTaxonName.of(taxonId), parent == null ? null : parent.name(), canonicalName,
                canonicalName, null, rank == null ? null : EolRank.of(rank),
                pageId == null ? null : EolPageId.of(pageId), null, PROVENANCE);
    }

    private static final EolTaxon LIFE = page("eol-000000000001", null, "Life", null, "2913056");
    private static final EolTaxon ARTHROPODA = page("eol-000000884395", LIFE, "Arthropoda", "phylum", "164");
    private static final EolTaxon INSECTA = page("eol-000000976489", ARTHROPODA, "Insecta", "class", "344");
    private static final EolTaxon HYMENOPTERA = page("eol-000000987355", INSECTA, "Hymenoptera", "order", "648");
    private static final EolTaxon VESPOIDEA = page("eol-000002000001", HYMENOPTERA, "Vespoidea", "superfamily", "698");
    private static final EolTaxon EUMENIDAE = page("eol-000002000002", VESPOIDEA, "Eumenidae", "family", "51384155");
    private static final EolTaxon POLISTES = page("eol-000002000003", EUMENIDAE, "Polistes", "genus", "31072");
    private static final EolTaxon POLISTES_AURIFER = page("eol-000002000004", POLISTES, "Polistes aurifer", "species",
            "985049");
    private static final EolTaxon ARACHNIDA = page("eol-000000890725", ARTHROPODA, "Arachnida", "class", "165");
    private static final EolTaxon ARANEAE = page("eol-000000890726", ARACHNIDA, "Araneae", "order", "166");
    private static final EolTaxon CHORDATA = page("eol-000000580649", LIFE, "Chordata", "phylum", "694");
    private static final EolTaxon AVES = page("eol-000000660136", CHORDATA, "Aves", "class", "695");
    private static final EolTaxon SULIFORMES = page("eol-000000690016", AVES, "Suliformes", "order", null);
    private static final EolTaxon SULIDAE = page("eol-000000690045", SULIFORMES, "Sulidae", "family", "7984");
    private static final EolTaxon MORUS_GANNET = page("eol-000000690046", SULIDAE, "Morus", "genus", "45509064");

    private static final List<List<EolTaxon>> LINEAGES = List.of(
            List.of(LIFE),
            List.of(LIFE, ARTHROPODA, INSECTA, HYMENOPTERA, VESPOIDEA),
            List.of(LIFE, ARTHROPODA, INSECTA, HYMENOPTERA, VESPOIDEA, EUMENIDAE, POLISTES),
            List.of(LIFE, ARTHROPODA, INSECTA, HYMENOPTERA, VESPOIDEA, EUMENIDAE, POLISTES, POLISTES_AURIFER),
            List.of(LIFE, CHORDATA, AVES, SULIFORMES, SULIDAE, MORUS_GANNET),
            List.of(LIFE, ARTHROPODA, ARACHNIDA, ARANEAE));

    /** The EOL import over {@link #LINEAGES}, each page found by id; no release at all when {@code released} is false. */
    private static EolHierarchyQuery pages(boolean released) {
        Map<EolPageId, List<EolTaxon>> byPage = new LinkedHashMap<EolPageId, List<EolTaxon>>();
        for (List<EolTaxon> lineage : LINEAGES) {
            byPage.put(lineage.getLast().pageId(), lineage);
        }
        EolHierarchyQuery.TaxonQuery taxa = (EolHierarchyQuery.TaxonQuery) Proxy.newProxyInstance(
                EolHierarchyQuery.class.getClassLoader(), new Class<?>[]{EolHierarchyQuery.TaxonQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("byPageId")) {
                        return Optional.ofNullable(byPage.get((EolPageId) args[0])).map(List::getLast);
                    }
                    if (method.getName().equals("lineage") && args[0] instanceof EolPageId pageId) {
                        return Optional.ofNullable(byPage.get(pageId)).map(EolLineage::of);
                    }
                    throw new AssertionError("unexpected " + method.getName());
                });
        EolHierarchyQuery.ReleaseQuery releases = (EolHierarchyQuery.ReleaseQuery) Proxy.newProxyInstance(
                EolHierarchyQuery.class.getClassLoader(), new Class<?>[]{EolHierarchyQuery.ReleaseQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("current")) {
                        return released ? Optional.of(new EolHierarchyRelease(RELEASE, "3.2", "1",
                                "0123456789abcdef0123456789abcdef", Instant.EPOCH, 1L, 0L)) : Optional.empty();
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

    /** A library that records each attribution, failing the first {@code failuresLeft}. */
    private static final class RecordingLibrary implements LibraryCommand {
        private final List<CitationAttribution> attributed = new ArrayList<CitationAttribution>();
        private int failuresLeft;

        @Override
        public CitationCommand citations() {
            throw new AssertionError("the correction attributes; it never writes a citation alone");
        }

        @Override
        public CitationAssociationCommand citationAssociations() {
            throw new AssertionError("the correction attributes; it never writes an association alone");
        }

        @Override
        public void attributeCitation(CitationAttribution attribution) {
            if (failuresLeft > 0) {
                failuresLeft--;
                throw new IllegalStateException("library unavailable");
            }
            attributed.add(attribution);
        }
    }

    /** A receiver of EOL pages: holds its rank once committed, and records what it prepared. */
    private static final class PageReceiver implements IdentificationReceiver<PagePlacement> {
        private final String slug;
        private final String anchor;
        private final EntityName lands;
        private boolean held;
        /** A refusal of the page while asking whether it is catalogued: a name it cannot slug, say. */
        private @Nullable RuntimeException cataloguedRefusal;
        /** A refusal of the page on its data, before the model call. */
        private @Nullable RuntimeException dataRefusal;
        /** A refusal after the model call (the species' growth habit, say). */
        private @Nullable RuntimeException prepareFailure;
        private @Nullable RuntimeException pageCitationFailure;
        /** The description calls this receiver made: each after running the caller's {@code beforeModelCall}. */
        private int modelCalls;
        private final List<EolPlacement> asked = new ArrayList<EolPlacement>();
        private final List<PagePlacement> prepared = new ArrayList<PagePlacement>();
        private int commits;

        private final boolean pageIdInSlug;

        /**
         * {@code pageIdInSlug}: the receiver names its EOL page citations {@code eol-<rank>-<page id>}, as plants and
         * arachnids do, else {@code eol-<rank>}, as insects do.
         */
        PageReceiver(String slug, String anchor, EntityName lands, boolean pageIdInSlug) {
            this.slug = slug;
            this.anchor = anchor;
            this.lands = lands;
            this.pageIdInSlug = pageIdInSlug;
        }

        EntityRef ref() {
            return new EntityRef(domain(), lands);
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
            return Set.of(anchor);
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
        public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
            throw new AssertionError("a correction has no model answer");
        }

        @Override
        public PagePlacement prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
            throw new AssertionError("a correction has no model answer");
        }

        @Override
        public Optional<EntityRef> catalogued(EolPlacement placement) {
            asked.add(placement);
            if (cataloguedRefusal != null) {
                throw cataloguedRefusal;
            }
            return held ? Optional.of(ref()) : Optional.empty();
        }

        @Override
        public PagePlacement prepare(PagePlacement page, Runnable beforeModelCall) {
            if (dataRefusal != null) {
                throw dataRefusal;
            }
            beforeModelCall.run();
            modelCalls++;
            if (prepareFailure != null) {
                throw prepareFailure;
            }
            prepared.add(page);
            return page;
        }

        @Override
        public OnlineSource pageCitation(EntityRef landed, EolPlacement placement) {
            if (pageCitationFailure != null) {
                throw pageCitationFailure;
            }
            EolPageId pageId = placement.placed().pageId();
            String name = "eol-" + NamedValues.value(landed.name()) + (pageIdInSlug ? "-" + NamedValues.value(pageId) : "");
            return Eol.citation(CitationName.of(name), pageId, slug + " page", null, null, null);
        }

        @Override
        public EntityRef commit(PagePlacement page) {
            commits++;
            held = true;
            return ref();
        }
    }

    private final PageReceiver insectPages = new PageReceiver("insects", "Insecta",
            InsectSpeciesName.of("polistes-aurifer"), false);
    private final PageReceiver arachnidPages = new PageReceiver("arachnids", "Arachnida",
            ArachnidOrderName.of("araneae"), true);
    private final ScriptedVision noVision = new ScriptedVision(SPIDER);

    private IdentificationCommand pageCommand(EolHierarchyQuery eol) {
        return new IdentificationCommandImpl(GateResilience.open(), budget, noVision, eol, store,
                List.of(insectPages, arachnidPages), library);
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
        EntityRef landed = pageCommand(pages(true)).catalogue(PAT, links("985049"), true);

        assertThat(landed).isEqualTo(new EntityRef(new Domain("insects"), InsectSpeciesName.of("polistes-aurifer")));
        assertThat(budget.reserved).as("charged exactly once, before the one description call").hasValue(1);
        assertThat(insectPages.modelCalls).isEqualTo(1);
        assertThat(insectPages.prepared).singleElement().satisfies(page -> {
            assertThat(page.naturalist()).isEqualTo(PAT);
            assertThat(page.placement().placed()).isEqualTo(POLISTES_AURIFER);
            assertThat(page.placement().lineage()).isEqualTo(EolLineage.of(LINEAGES.get(3)));
            assertThat(page.placement().release()).isEqualTo(RELEASE);
        });
        assertThat(insectPages.commits).isEqualTo(1);
        assertThat(arachnidPages.asked).isEmpty();
        assertThat(noVision.identifyCalls).hasValue(0);
        assertThat(store.calls).isEmpty();

        assertThat(library.attributed).hasSize(3).allSatisfy(attribution -> {
            assertThat(attribution.subject()).isEqualTo(landed);
            assertThat(attribution.note()).isEqualTo(CORRECTION_NOTE);
        });
        List<Citation> citations = library.attributed.stream().map(CitationAttribution::citation).toList();
        assertThat(citations).extracting(c -> NamedValues.value(c.name())).containsExactly(
                "eol-polistes-aurifer",
                "bugguide-net-polistes-aurifer-" + sha256Prefix(BUGGUIDE),
                "inaturalist-org-polistes-aurifer-" + sha256Prefix(INATURALIST));
        assertThat(citations).allSatisfy(c -> assertThat(c).isInstanceOf(OnlineSource.class));
        OnlineSource eolPage = (OnlineSource) citations.get(0);
        assertThat(eolPage.authorityReference().source()).isEqualTo(Eol.SOURCE);
        assertThat(eolPage.authorityReference().url()).isEqualTo(Eol.deepLink(EolPageId.of("985049")));
        OnlineSource bugguide = (OnlineSource) citations.get(1);
        assertThat(bugguide.authorityReference().source().id()).isEqualTo("bugguide-net");
        assertThat(bugguide.authorityReference().source().displayName()).isEqualTo("bugguide.net");
        assertThat(bugguide.authorityReference().url()).isEqualTo(WebAddress.of(BUGGUIDE));
        OnlineSource inaturalist = (OnlineSource) citations.get(2);
        assertThat(inaturalist.authorityReference().source().id()).isEqualTo("inaturalist-org");
        assertThat(inaturalist.authorityReference().source().displayName()).isEqualTo("inaturalist.org");
    }

    @Test
    void newPage_withoutVision_refusedNothingWritten() {
        IdentificationCommand command = pageCommand(pages(true));

        assertThat(refusal(() -> command.catalogue(PAT, links("985049"), false)))
                .isEqualTo(IdentificationRefused.Reason.NEEDS_VISION);
        assertThat(budget.reserved).hasValue(0);
        assertThat(insectPages.prepared).isEmpty();
        assertThat(insectPages.commits).isZero();
        assertThat(library.attributed).isEmpty();
    }

    @Test
    void cataloguedPage_withoutVision_citesAndChargesNothing() {
        insectPages.held = true;

        EntityRef landed = pageCommand(pages(true)).catalogue(PAT, links("985049"), false);

        assertThat(landed).isEqualTo(insectPages.ref());
        assertThat(budget.reserved).hasValue(0);
        assertThat(insectPages.prepared).isEmpty();
        assertThat(insectPages.commits).isZero();
        assertThat(library.attributed).hasSize(3)
                .allSatisfy(attribution -> assertThat(attribution.subject()).isEqualTo(landed));
    }

    @Test
    void samePageTwice_chargesOnce() {
        IdentificationCommand command = pageCommand(pages(true));

        EntityRef first = command.catalogue(PAT, links("985049"), true);
        EntityRef second = command.catalogue(PAT, links("985049"), true);

        assertThat(second).isEqualTo(first);
        assertThat(budget.reserved).hasValue(1);
        assertThat(insectPages.prepared).hasSize(1);
        assertThat(insectPages.commits).isEqualTo(1);
        // the library keeps each citation once: re-attributing is its no-op
        assertThat(library.attributed).hasSize(6);
    }

    @Test
    void unknownPage_refused() {
        assertThat(refusal(() -> pageCommand(pages(true)).catalogue(PAT, links("999999999"), true)))
                .isEqualTo(IdentificationRefused.Reason.UNKNOWN_PAGE);
        assertThat(refusal(() -> pageCommand(pages(false)).catalogue(PAT, links("985049"), true)))
                .as("no release imported: no page is known")
                .isEqualTo(IdentificationRefused.Reason.UNKNOWN_PAGE);
        assertThat(budget.reserved).hasValue(0);
        assertThat(insectPages.asked).isEmpty();
        assertThat(library.attributed).isEmpty();
    }

    @Test
    void unrankedPage_refused() {
        IdentificationCommand command = pageCommand(pages(true));

        assertThat(refusal(() -> command.catalogue(PAT, links("698"), true)))
                .as("Vespoidea is a superfamily")
                .isEqualTo(IdentificationRefused.Reason.RANK_NOT_IDENTIFIABLE);
        assertThat(refusal(() -> command.catalogue(PAT, links("2913056"), true)))
                .as("Life has no rank")
                .isEqualTo(IdentificationRefused.Reason.RANK_NOT_IDENTIFIABLE);
        assertThat(insectPages.asked).isEmpty();
        assertThat(budget.reserved).hasValue(0);
        assertThat(library.attributed).isEmpty();
    }

    @Test
    void pageOutsideReceivers_refused() {
        assertThat(refusal(() -> pageCommand(pages(true)).catalogue(PAT, links("45509064"), true)))
                .as("Morus the gannet is a bird")
                .isEqualTo(IdentificationRefused.Reason.NO_RECEIVER);
        assertThat(insectPages.asked).isEmpty();
        assertThat(arachnidPages.asked).isEmpty();
        assertThat(budget.reserved).hasValue(0);
        assertThat(library.attributed).isEmpty();
    }

    @Test
    void budgetExhausted_refusedBeforeTheModelCall() {
        budget.exhausted = true;

        IdentificationCommand command = pageCommand(pages(true));
        assertThatThrownBy(() -> command.catalogue(PAT, links("31072"), true))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused -> {
                    assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUDGET_EXHAUSTED);
                    assertThat(refused.detail()).isEqualTo(LimitKind.DAILY.name());
                    assertThat(refused.resetAt()).isEqualTo(Instant.EPOCH);
                });
        assertThat(insectPages.modelCalls).as("no text-generation call").isZero();
        assertThat(insectPages.prepared).isEmpty();
        assertThat(insectPages.commits).isZero();
        assertThat(library.attributed).isEmpty();
        assertThat(budget.refusedWho).as("the refusal is recorded as a usage event").containsExactly(PAT);
        assertThat(violations("catalogue.withinBudget", Level.ERROR)).isEqualTo(1.0);
    }

    /**
     * A receiver refuses a page whose canonical name slugs to no catalogue name while asking whether it is catalogued
     * (its {@code pageName} rule, J4): the correction costs no budget, calls no model and cites nothing.
     */
    @Test
    void pageNameRefusedByCatalogued_chargesNothingAndCallsNoModel() {
        InvariantViolationException pageName = new InvariantViolationException("insects.catalogued.pageName",
                Set.of());
        insectPages.cataloguedRefusal = pageName;

        assertThatThrownBy(() -> pageCommand(pages(true)).catalogue(PAT, links("985049"), true))
                .isSameAs(pageName);
        assertThat(budget.reserved).as("nothing charged").hasValue(0);
        assertThat(budget.refusedWho).as("no usage event").isEmpty();
        assertThat(insectPages.modelCalls).as("no model call").isZero();
        assertThat(insectPages.prepared).isEmpty();
        assertThat(insectPages.commits).isZero();
        assertThat(library.attributed).isEmpty();
    }

    @Test
    void receiverRefusalBeforeTheModelCall_chargesNothing() {
        InvariantViolationException refusedOnData = new InvariantViolationException("insects.prepare", Set.of());
        insectPages.dataRefusal = refusedOnData;

        assertThatThrownBy(() -> pageCommand(pages(true)).catalogue(PAT, links("985049"), true))
                .isSameAs(refusedOnData);
        assertThat(budget.reserved).as("nothing charged").hasValue(0);
        assertThat(budget.refusedWho).as("no usage event").isEmpty();
        assertThat(insectPages.modelCalls).isZero();
        assertThat(insectPages.commits).isZero();
        assertThat(library.attributed).isEmpty();
    }

    @Test
    void citationFailure_stillReturnsRank() {
        library.failuresLeft = 1;

        EntityRef landed = pageCommand(pages(true)).catalogue(PAT, links("985049"), true);

        assertThat(landed).isEqualTo(insectPages.ref());
        assertThat(insectPages.commits).isEqualTo(1);
        assertThat(library.attributed).as("the EOL page failed; the other two links are cited").hasSize(2);
    }

    @Test
    void citationNotBuilt_countedAsBuild_othersStillWritten() {
        insectPages.pageCitationFailure = new IllegalStateException("no page citation");

        EntityRef landed = pageCommand(pages(true)).catalogue(PAT, links("985049"), true);

        assertThat(landed).isEqualTo(insectPages.ref());
        assertThat(violations("catalogue.citationBuild", Level.ERROR)).isEqualTo(1.0);
        assertThat(violations("catalogue.citationAttribute", Level.ERROR)).isZero();
        assertThat(library.attributed).as("the EOL page was not built; the other two links are cited").hasSize(2);
    }

    @Test
    void receiverRefusal_propagatesUnchanged() {
        InvariantViolationException refusedByReceiver = new InvariantViolationException("plants.prepare", Set.of());
        insectPages.prepareFailure = refusedByReceiver;

        assertThatThrownBy(() -> pageCommand(pages(true)).catalogue(PAT, links("985049"), true))
                .isSameAs(refusedByReceiver);
        assertThat(budget.reserved).as("refused after the model call: the unit is spent").hasValue(1);
        assertThat(insectPages.commits).isZero();
        assertThat(library.attributed).isEmpty();
    }

    @Test
    void pageCitation_isTheLandedReceiversOwnScheme() {
        arachnidPages.held = true;

        EntityRef landed = pageCommand(pages(true)).catalogue(PAT, links("166"), false);

        assertThat(landed).isEqualTo(arachnidPages.ref());
        assertThat(library.attributed).hasSize(3);
        assertThat(NamedValues.value(library.attributed.getFirst().citation().name()))
                .as("plants and arachnids name an EOL page citation eol-<rank>-<page id>")
                .isEqualTo("eol-araneae-166");
        assertThat(NamedValues.value(library.attributed.get(1).citation().name()))
                .isEqualTo("bugguide-net-araneae-" + sha256PrefixUnchecked(BUGGUIDE));
        assertThat(insectPages.asked).isEmpty();
    }

    private static String sha256PrefixUnchecked(String url) {
        try {
            return sha256Prefix(url);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
