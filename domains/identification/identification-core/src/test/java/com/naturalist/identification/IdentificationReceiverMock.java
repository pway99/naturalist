package com.naturalist.identification;

import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantOrderName;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The one stand-in for {@link IdentificationReceiver}, for this module's tests and, through
 * {@code IdentificationTestContext}, for other modules' moves of a photo to an EOL page. The port is implemented by
 * the organism domains, which identification must not depend on, so the tests of the pipeline and of its routing share
 * this one, with the three domains' real anchors and aliases ({@link #insects}, {@link #arachnids}, {@link #plants}).
 *
 * <p>It lands every answer and every page on one rank, which it holds once committed, and keeps what it was handed.
 * A test that needs a receiver that refuses or fails says where ({@link #refuseCatalogued}, {@link #refusePage},
 * {@link #failAfterModelCall}, {@link #failPageCitation}, {@link #failCommit}).
 */
public final class IdentificationReceiverMock implements IdentificationReceiver<IdentificationReceiverMock.Prepared> {

    private static final Observer observer = Observer.forClass(IdentificationReceiverMock.class);

    /** What a receiver prepared: a photo's answer or a correction's page, never both. */
    public record Prepared(@Nullable PlacedAnswer answer, @Nullable PagePlacement page) {
    }

    private record Domain(String value) implements DomainId {
    }

    private final String slug;
    private final String anchor;
    private final Set<String> aliases;
    private final EntityName lands;
    private final boolean pageIdInSlug;

    private final List<PlacedAnswer> followUpsAsked = new ArrayList<>();
    private final List<PlacedAnswer> answers = new ArrayList<>();
    private final List<@Nullable String> followUpReplies = new ArrayList<>();
    private final List<EolPlacement> asked = new ArrayList<>();
    private final List<PagePlacement> pages = new ArrayList<>();
    private final List<Prepared> committed = new ArrayList<>();
    private int modelCalls;

    private boolean held;
    private boolean alwaysExplains;
    private boolean untitledPageCitation;
    private @Nullable List<RankCitation> returnedCitations = List.of();
    private boolean returnsNothing;
    private boolean returnsNoRank;
    private @Nullable FollowUpTurn followUp;
    private Runnable whenPrompted = () -> {
    };
    private Runnable whenCommitted = () -> {
    };
    private @Nullable RuntimeException cataloguedRefusal;
    private @Nullable RuntimeException pageRefusal;
    private @Nullable RuntimeException modelCallFailure;
    private @Nullable RuntimeException pageCitationFailure;
    private @Nullable RuntimeException commitFailure;

    /**
     * {@code pageIdInSlug}: the receiver names its EOL page citations {@code eol-<rank>-<page id>}, as plants and
     * arachnids do, else {@code eol-<rank>}, as insects do.
     */
    private IdentificationReceiverMock(String slug, String anchor, Set<String> aliases, EntityName lands,
                                       boolean pageIdInSlug) {
        this.slug = Objects.requireNonNull(slug, "slug");
        this.anchor = Objects.requireNonNull(anchor, "anchor");
        this.aliases = Set.copyOf(aliases);
        this.lands = Objects.requireNonNull(lands, "lands");
        this.pageIdInSlug = pageIdInSlug;
    }

    static IdentificationReceiverMock insects() {
        return insects("insects");
    }

    /** A receiver of insects under another domain's name: the defect of two receivers with one anchor. */
    static IdentificationReceiverMock insects(String slug) {
        observer.arguments("insects", i -> i
                .notBlank(slug, "slug"))
                .throwWhenInvalid();
        return new IdentificationReceiverMock(slug, "Insecta", Set.of("Insecta"),
                InsectSpeciesName.of("polistes-aurifer"), false);
    }

    static IdentificationReceiverMock arachnids() {
        return new IdentificationReceiverMock("arachnids", "Arachnida", Set.of("Arachnida"),
                ArachnidOrderName.of("araneae"), true);
    }

    static IdentificationReceiverMock plants() {
        return new IdentificationReceiverMock("plants", "Archaeplastida", Set.of("Plantae", "Archaeplastida"),
                PlantOrderName.of("fagales"), true);
    }

    static IdentificationReceiverMock vertebrates() {
        return new IdentificationReceiverMock("vertebrates", "Reptilia", Set.of("Aves", "Reptilia", "Sauropsida"),
                VertebrateOrderName.of("squamata"), true);
    }

    /** Holds the rank it lands on already, as if it had been catalogued before the test. */
    public IdentificationReceiverMock hold() {
        held = true;
        return this;
    }

    /** Shows the model's routing line even when EOL agrees, as the arachnids' receiver does. */
    IdentificationReceiverMock alwaysExplain() {
        alwaysExplains = true;
        return this;
    }

    /** Asks for {@code turn} on the open vision exchange. */
    IdentificationReceiverMock askFollowUp(FollowUpTurn turn) {
        observer.arguments("askFollowUp", i -> i
                .valueObject(turn, "turn"))
                .throwWhenInvalid();
        followUp = turn;
        return this;
    }

    /** Runs {@code action} when the pipeline asks for the expert to name in its prompt, just before the vision call. */
    IdentificationReceiverMock whenPrompted(Runnable action) {
        observer.arguments("whenPrompted", i -> i
                .notNull(action, "action"))
                .throwWhenInvalid();
        whenPrompted = action;
        return this;
    }

    /** Runs {@code action} after every commit, so the domain's {@link RankPhotoKeeperMock} can hold the new rank. */
    IdentificationReceiverMock whenCommitted(Runnable action) {
        observer.arguments("whenCommitted", i -> i
                .notNull(action, "action"))
                .throwWhenInvalid();
        whenCommitted = action;
        return this;
    }

    /** Refuses a page while asked whether it is catalogued: a name it cannot slug, say. */
    IdentificationReceiverMock refuseCatalogued(RuntimeException refusal) {
        cataloguedRefusal = failure("refuseCatalogued", refusal);
        return this;
    }

    /** Refuses a page on its data, before the model call. */
    public IdentificationReceiverMock refusePage(RuntimeException refusal) {
        pageRefusal = failure("refusePage", refusal);
        return this;
    }

    /** Refuses a page after the model call: the species' growth habit, say. */
    IdentificationReceiverMock failAfterModelCall(RuntimeException refusal) {
        modelCallFailure = failure("failAfterModelCall", refusal);
        return this;
    }

    /** Fails to build the citation of a page. */
    IdentificationReceiverMock failPageCitation(RuntimeException refusal) {
        pageCitationFailure = failure("failPageCitation", refusal);
        return this;
    }

    /** Cites a page without a title, which the library refuses to write. */
    IdentificationReceiverMock citePageWithoutTitle() {
        untitledPageCitation = true;
        return this;
    }

    /** Returns {@code cited} from every commit, for the pipeline to write. They may be ones the library refuses. */
    IdentificationReceiverMock returnCitations(RankCitation... cited) {
        observer.arguments("returnCitations", i -> i
                .notNull(cited, "cited"))
                .throwWhenInvalid();
        returnedCitations = Arrays.asList(cited);
        return this;
    }

    /** Returns null for the citations from every commit, which breaks {@link Catalogued}'s rules. */
    IdentificationReceiverMock returnNullCitations() {
        returnedCitations = null;
        return this;
    }

    /** Returns null from every commit, in place of a {@link Catalogued}. */
    IdentificationReceiverMock returnNothing() {
        returnsNothing = true;
        return this;
    }

    /** Returns from every commit a {@link Catalogued} whose identified rank is null. */
    IdentificationReceiverMock returnNoRank() {
        returnsNoRank = true;
        return this;
    }

    /** Fails the catalogue write. */
    IdentificationReceiverMock failCommit(RuntimeException refusal) {
        commitFailure = failure("failCommit", refusal);
        return this;
    }

    /**
     * Holds nothing again, and forgets what it was handed and the failures it was told of, for a mock that several
     * tests share. What it does when prompted or on a commit, and what a commit returns, stay as they were set.
     */
    void forget() {
        followUpsAsked.clear();
        answers.clear();
        followUpReplies.clear();
        asked.clear();
        pages.clear();
        committed.clear();
        modelCalls = 0;
        held = false;
        cataloguedRefusal = null;
        pageRefusal = null;
        modelCallFailure = null;
        pageCitationFailure = null;
        commitFailure = null;
    }

    private static RuntimeException failure(String method, RuntimeException failure) {
        observer.arguments(method, i -> i
                .notNull(failure, "failure"))
                .throwWhenInvalid();
        return failure;
    }

    /** The rank every answer and page lands on. */
    public EntityRef ref() {
        return new EntityRef(domain(), lands);
    }

    /** Every answer it was asked a follow-up turn for, oldest first. */
    List<PlacedAnswer> followUpsAsked() {
        return List.copyOf(followUpsAsked);
    }

    /** Every photo's answer it prepared, oldest first. */
    List<PlacedAnswer> answers() {
        return List.copyOf(answers);
    }

    /** The model's follow-up reply handed over with each of {@link #answers}, null where there was no second turn. */
    List<@Nullable String> followUpReplies() {
        return new ArrayList<>(followUpReplies);
    }

    /** Every placement it was asked whether it holds, oldest first. */
    List<EolPlacement> asked() {
        return List.copyOf(asked);
    }

    /** Every correction's page it prepared, oldest first. */
    public List<PagePlacement> pages() {
        return List.copyOf(pages);
    }

    /** The description calls it made, each after running the caller's {@code beforeModelCall}. */
    int modelCalls() {
        return modelCalls;
    }

    /** What it committed, oldest first. */
    List<Prepared> committed() {
        return List.copyOf(committed);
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
        return alwaysExplains;
    }

    @Override
    public String expertWord() {
        whenPrompted.run();
        return slug + "-expert";
    }

    @Override
    public Optional<ReceiverExtras> extras() {
        return Optional.empty();
    }

    @Override
    public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
        observer.arguments("followUp", i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        followUpsAsked.add(answer);
        return Optional.ofNullable(followUp);
    }

    @Override
    public Prepared prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
        observer.arguments("prepare", i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        answers.add(answer);
        followUpReplies.add(followUpReplyJson);
        return new Prepared(answer, null);
    }

    @Override
    public Optional<EntityRef> catalogued(EolPlacement placement) {
        observer.arguments("catalogued", i -> i
                .readModel(placement, "placement"))
                .throwWhenInvalid();
        asked.add(placement);
        throwIfSet("catalogued", cataloguedRefusal);
        return held ? Optional.of(ref()) : Optional.empty();
    }

    @Override
    public Prepared prepare(PagePlacement page, Runnable beforeModelCall) {
        observer.arguments("prepare", i -> i
                .valueObject(page, "page")
                .notNull(beforeModelCall, "beforeModelCall"))
                .throwWhenInvalid();
        throwIfSet("prepare", pageRefusal);
        beforeModelCall.run();
        modelCalls++;
        throwIfSet("prepare", modelCallFailure);
        pages.add(page);
        return new Prepared(null, page);
    }

    @Override
    public OnlineSource pageCitation(EntityRef landed, EolPlacement placement) {
        observer.arguments("pageCitation", i -> i
                .valueObject(landed, "landed")
                .readModel(placement, "placement"))
                .throwWhenInvalid();
        throwIfSet("pageCitation", pageCitationFailure);
        EolPageId pageId = placement.placed().pageId();
        String name = "eol-" + NamedValues.value(landed.name())
                + (pageIdInSlug ? "-" + NamedValues.value(pageId) : "");
        return Eol.citation(CitationName.of(name), pageId, untitledPageCitation ? "" : slug + " page",
                null, null, null);
    }

    @Override
    public Catalogued commit(Prepared prepared) {
        observer.arguments("commit", i -> i
                .notNull(prepared, "prepared"))
                .throwWhenInvalid();
        throwIfSet("commit", commitFailure);
        committed.add(prepared);
        held = true;
        whenCommitted.run();
        if (returnsNothing) {
            return null;
        }
        return new Catalogued(returnsNoRank ? null : ref(), returnedCitations);
    }

    /** Throws the failure a test set for this step, if it set one. */
    private static void throwIfSet(String method, @Nullable RuntimeException failure) {
        observer.state(method, i -> i
                .isTrue(failure == null, "working"))
                .throwWhenInvalid(() -> failure);
    }
}
