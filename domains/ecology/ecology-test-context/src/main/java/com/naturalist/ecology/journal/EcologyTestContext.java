package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.test.context.TestGraph;
import com.naturalist.zone.ZoneCommand;
import com.naturalist.zone.ZoneQuery;

import java.util.Set;

/**
 * Pre-wired, in-memory read and write surface for the ecology journal, for the console's tests. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives once, in ecology-core's
 * {@code EcologyTestContextInternal} plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes. Two outside-world ports the journal reaches, the {@link ImageStore} and
 * the {@link Catalog} its participants are checked against, are the caller's; the third, the
 * {@link IdentificationCommand} a sighting's identify row runs, is an {@link EcologyScriptedIdentificationCommand}
 * the caller scripts through {@link #identificationCommand()}. The organism domains an approved photo reaches are an
 * {@link EcologyRecordingSharedPhotoReceivers}, read through {@link #sharedPhotoReceivers()}.
 *
 * <p>Test data goes into the supplied database through the ecology {@code *TestEntitySource} classes; do not
 * grow write methods on this class.
 */
public class EcologyTestContext {

    private static final Observer observer = Observer.forClass(EcologyTestContext.class);

    private final TestGraph graph;
    private final EcologyScriptedIdentificationCommand identification;

    private EcologyTestContext(TestGraph graph, EcologyScriptedIdentificationCommand identification) {
        this.graph = graph;
        this.identification = identification;
    }

    public static EcologyTestContext create(NaturalistDatabase db, ImageStore imageStore, Catalog catalog) {
        observer.arguments("create", i -> i
                .notNull(db, "db")
                .notNull(imageStore, "imageStore")
                .notNull(catalog, "catalog"))
                .throwWhenInvalid();
        TestGraph graph = TestGraph.create(db);
        EcologyTestContextInternal context = graph.context(EcologyTestContextInternal.class);
        context.fake(ImageStore.class, imageStore);
        context.fake(Catalog.class, catalog);
        EcologyScriptedIdentificationCommand identification = new EcologyScriptedIdentificationCommand();
        context.fake(IdentificationCommand.class, identification);
        return new EcologyTestContext(graph, identification);
    }

    /**
     * The journal's real reads over {@code db}, each recorded, for a page in another domain that should read only some of
     * the journal, or none of it. {@code expected} names the reads it passes on, as
     * {@code sightings.forNaturalistAndParticipant}; any other is refused.
     */
    public static EcologyRecordingJournalQuery recordingJournalQuery(NaturalistDatabase db, String... expected) {
        observer.arguments("recordingJournalQuery", i -> i
                .notNull(db, "db")
                .notNull(expected, "expected"))
                .throwWhenInvalid();
        return new EcologyRecordingJournalQuery(TestGraph.create(db).get(JournalQuery.class), Set.of(expected));
    }

    public JournalQuery journalQuery() {
        return graph.get(JournalQuery.class);
    }

    public JournalCommand journalCommand() {
        return graph.get(JournalCommand.class);
    }

    /**
     * This context's {@link #journalCommand()}, each command recorded, for a page in another domain that should run
     * only some of the journal's commands, or must not reach them. {@code expected} names the commands it passes on, as
     * {@code sightings.recordIdentified}; any other is refused. Read what they did through {@link #journalQuery()}.
     */
    public EcologyRecordingJournalCommand recordingJournalCommand(String... expected) {
        observer.arguments("recordingJournalCommand", i -> i
                .notNull(expected, "expected"))
                .throwWhenInvalid();
        return new EcologyRecordingJournalCommand(journalCommand(), Set.of(expected));
    }

    /** The review queue's reads: the photos submitted for sharing, across naturalists. */
    public PhotoReviewQuery photoReviewQuery() {
        return graph.get(PhotoReviewQuery.class);
    }

    /** The review queue's decisions; an approval reaches {@link #sharedPhotoReceivers()}. */
    public PhotoReviewCommand photoReviewCommand() {
        return graph.get(PhotoReviewCommand.class);
    }

    /** The organism domains an approved photo reaches, recording what each was handed. */
    public EcologyRecordingSharedPhotoReceivers sharedPhotoReceivers() {
        return graph.get(EcologyRecordingSharedPhotoReceivers.class);
    }

    /** The photo store's reads, which the review page's image route serves from. */
    public PhotoQuery photoQuery() {
        return graph.get(PhotoQuery.class);
    }

    /** The identification a sighting's identify row runs: script its outcome and count its calls here. */
    public EcologyScriptedIdentificationCommand identificationCommand() {
        return identification;
    }

    public ConditionQuery conditionQuery() {
        return graph.get(ConditionQuery.class);
    }

    public PatternQuery patternQuery() {
        return graph.get(PatternQuery.class);
    }

    /** The catalogue entries a participant can be, as the participant picker offers them. */
    public ParticipantQuery participantQuery() {
        return graph.get(ParticipantQuery.class);
    }

    /**
     * The participant search over this context's catalogue with the caller's codec in place of the mock stack's: for
     * a test of what the picker offers when the codec supports fewer domains. The codec is a domain service the graph
     * builds, so it cannot be faked in the graph; this builds the one search over it.
     */
    public ParticipantQuery participantQuery(ParticipantRefCodec codec) {
        observer.arguments("participantQuery", i -> i
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        return new EcologyParticipantQueryImpl(graph.get(Catalog.class), codec,
                graph.get(EcologySharedPhotoReceivers.class));
    }

    /** The garden's zones and sub-zones, as the journal's forms offer them. */
    public ZoneQuery zoneQuery() {
        return graph.get(ZoneQuery.class);
    }

    /** The garden's zone commands, for a test that changes who a zone is shared with. */
    public ZoneCommand zoneCommand() {
        return graph.get(ZoneCommand.class);
    }

    /** The in-memory codec the mock stack ships, over the insects and plants domains the fixtures draw from. */
    public ParticipantRefCodec participantRefCodec() {
        return graph.get(ParticipantRefCodec.class);
    }
}
