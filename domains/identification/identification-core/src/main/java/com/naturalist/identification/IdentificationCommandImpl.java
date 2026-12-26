package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.LibraryCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.usage.BudgetExceededException;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.Image;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.UnreadableImageException;
import com.naturalist.vision.VisionExchange;
import com.naturalist.vision.VisionService;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The one identification pipeline: storable check → rate gate → bulkhead → store the stripped upload in staging →
 * budget reservation → one vision call → EOL placement → routing → hand-off to the receiver whose anchor EOL's
 * lineage holds. Nothing here names a domain; each receiver brings its anchor, its space and its writes.
 *
 * <p>After the receiver's commit, the pipeline writes the citations the receiver returned, each in its own library
 * transaction; a citation that fails is counted and never fails the identification.
 *
 * <p>The {@code vision.identification} rate limit is acquired here, one permit per identification (not per
 * vision turn), strictly before {@link IdentificationBudget#reserve}, so a rate-rejected call never burns budget.
 * The {@code vision.identification} bulkhead then caps how many identifications run at once; its permit is held
 * for the rest of the call and released whether it returns or throws, and a full bulkhead also refuses before any
 * budget is reserved. All three gates surface as {@link IdentificationRefused}. The rate gate and the bulkhead
 * run before the upload is stored, so a call they refuse stores nothing; the budget reservation runs after the
 * store, so a photo the store refuses costs no identification; a budget refusal or a failure at any later stage
 * deletes the stored upload.
 *
 * <p>Before any gate, the observation's {@link GridCell} area is resolved from the claimed cell or the upload's
 * EXIF fix and the upload is stripped of its metadata; only the stripped upload is stored and shown to vision.
 *
 * <p>A reply that is not kept (the target not found, too many subjects, an address in the photo, no receiver)
 * deletes the staged photo and costs one identification, since the call was spent. When EOL cannot decide (no
 * imported release, {@code place} failing, or nothing placed), the answer is routed by the model's own class or
 * kingdom against the receivers' anchor aliases and marked as not checked against EOL. When a working release
 * placed the answer under no receiver's anchor, though the model named one, the model and EOL disagree on what
 * the organism is: the photo is deleted and the identification refused as {@code UNPLACEABLE}.
 */
@DomainService
class IdentificationCommandImpl implements IdentificationCommand {

    /** The resilience rate-limiter and bulkhead strategy gating one permit per identification. */
    static final String RATE_STRATEGY = "vision.identification";

    /** The image-store space a photo waits in until a receiver takes it. */
    static final String STAGING_SPACE = "identification";

    private static final Observer observer = Observer.forClass(IdentificationCommandImpl.class);

    private final RateLimiter rateLimiter;
    private final Bulkhead bulkhead;
    private final IdentificationBudget budget;
    private final VisionService visionService;
    private final EolHierarchyQuery eol;
    private final ImageStore imageStore;
    private final List<IdentificationReceiver<?>> receivers;
    private final PageCataloguer cataloguer;

    IdentificationCommandImpl(Resilience resilience,
                              IdentificationBudget budget,
                              VisionService visionService,
                              EolHierarchyQuery eol,
                              ImageStore imageStore,
                              List<IdentificationReceiver<?>> receivers,
                              LibraryCommand libraryCommand) {
        this.rateLimiter = resilience.rateLimiter(RATE_STRATEGY);
        this.bulkhead = resilience.bulkhead(RATE_STRATEGY);
        this.budget = budget;
        this.visionService = visionService;
        this.eol = eol;
        this.imageStore = imageStore;
        this.receivers = List.copyOf(receivers);
        this.cataloguer = new PageCataloguer(eol, this.receivers, libraryCommand);
    }

    @Override
    public EntityRef catalogue(NaturalistName naturalist, CorrectionLinks links, Boolean visionEntitled) {
        MethodObserver methodObserver = observer.forMethod("catalogue");
        methodObserver.arguments(i -> i
                .entityName(naturalist, "naturalist")
                .valueObject(links, "links")
                .notNull(visionEntitled, "visionEntitled"))
                .throwWhenInvalid();

        // FIND -- the page, its rank and its receiver, and the rank the catalogue already holds; writes nothing
        PageCataloguer.Landing landing = cataloguer.find(links);

        // VISION -- creating a rank calls a model, so only a naturalist entitled to one may set it off
        methodObserver.state(s -> s
                .isTrue(landing.held() != null || visionEntitled, "visionEntitled"))
                .throwWhenInvalid(() -> new IdentificationRefused(
                        IdentificationRefused.Reason.NEEDS_VISION, null, null));

        // LAND -- creates the rank when none is held, then cites. The budget unit is reserved by the receiver's call of
        // it, after its checks of the page and immediately before its description call: a page it refuses on its data
        // costs nothing. A receiver's refusal of the page (an InvariantViolationException) reaches the caller as it is
        return cataloguer.land(landing, links, naturalist, () -> reserve(methodObserver, naturalist));
    }

    /**
     * BUDGET -- reserves one unit of {@code naturalist}'s identification budget for a correction's description call;
     * an exhausted budget is refused as {@code BUDGET_EXHAUSTED}, with its usage event ({@link #refuse}).
     */
    private void reserve(MethodObserver methodObserver, NaturalistName naturalist) {
        try {
            budget.reserve(naturalist);
        } catch (BudgetExceededException over) {
            throw refuse(methodObserver, naturalist, "withinBudget",
                    new IdentificationRefused(IdentificationRefused.Reason.BUDGET_EXHAUSTED,
                            over.limitKind().name(), over.resetAt()));
        }
    }

    @Override
    public IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                          String target, @Nullable String notes, @Nullable GridCell area) {
        MethodObserver methodObserver = observer.forMethod("identify");
        methodObserver.arguments(i -> i
                .valueObject(upload, "upload")
                .valueObject(metadata, "metadata")
                .entityName(naturalist, "naturalist")
                .notBlank(target, "target")
                .whenNotNull(target, c -> c.maxLength(target.strip(), MAX_TARGET_LENGTH, "target"))
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes")
                .valueObjectOrNull(area, "area"))
                .throwWhenInvalid();

        // The EXIF is read for the cell, then gone: neither the store nor vision sees the camera's
        // metadata. A strip can leave an upload that was not really an image with no image at all.
        GridCell observedArea = GridCell.resolve(area, upload);
        ImageUpload stripped = upload.withoutMetadata();
        methodObserver.state(s -> s.valueObject(stripped, "strippedUpload")).throwWhenInvalid();
        Request request = new Request(stripped, metadata, naturalist, target.strip(),
                StringUtils.defaultIfBlank(notes, null), observedArea);

        // STORABLE -- a photo the store cannot use is refused before any rate, budget or vision spend.
        imageStore.requireStorable(stripped);

        // RATE GATE -- one permit per identification (not per vision turn); refuses before any budget
        // reservation or vision spend, so a rate-rejected call burns no budget and stores nothing.
        try {
            rateLimiter.execute(() -> {
            });
        } catch (RateLimitExceededException rateLimited) {
            throw refuse(methodObserver, naturalist, "withinRate",
                    new IdentificationRefused(IdentificationRefused.Reason.RATE_LIMITED, null, null));
        }

        // BULKHEAD -- caps identifications in flight; a full bulkhead refuses before any budget reservation or
        // vision spend. The permit is held through the rest of the call and released whether it returns or throws.
        try {
            return bulkhead.execute(() -> storeReserveAndIdentify(methodObserver, request));
        } catch (BulkheadFullException full) {
            throw refuse(methodObserver, naturalist, "notBusy",
                    new IdentificationRefused(IdentificationRefused.Reason.BUSY, null, null));
        }
    }

    /** What the naturalist sent, checked and stripped. */
    private record Request(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist, String target,
                           @Nullable String notes, @Nullable GridCell area) {
    }

    /**
     * Records who was refused -- the naturalist and nothing else -- through the budget seam, which writes one
     * {@code identification-refused} usage event for client relations (a usage event that fails to write is counted
     * and the refusal still stands), then throws {@code refused} as a decision named {@code check}, under
     * the method observer of {@code identify} (or {@code catalogue}, for its budget refusal): every refusal is a decision of the identification, counted at ERROR (J2).
     * Returns only for the compiler; the caller writes {@code throw refuse(...)}.
     */
    private IdentificationRefused refuse(MethodObserver methodObserver, NaturalistName naturalist, String check,
                                         IdentificationRefused refused) {
        try {
            budget.refused(naturalist);
        } catch (RuntimeException e) {
            methodObserver.noticeError("usageEventInsert", e, Handling.SWALLOWED);
        }
        methodObserver.refused(check).throwWhenInvalid(() -> refused);
        return refused;
    }

    /** Run while holding a {@code vision.identification} bulkhead permit: store, reserve, ask, decide, hand off. */
    private IdentificationOutcome storeReserveAndIdentify(MethodObserver identifyObserver, Request request) {
        // STORE THE UPLOAD IN STAGING -- before the budget, so a refused photo or a full write bulkhead costs nothing
        FileName staged = imageStore.store(STAGING_SPACE, request.upload());
        MethodObserver methodObserver = observer.forMethod("storeReserveAndIdentify");

        // BUDGET RESERVATION -- refuses before any vision spend; the staged upload is deleted if a stage refuses or fails
        try {
            budget.reserve(request.naturalist());
        } catch (BudgetExceededException over) {
            // the upload goes first, so a refusal whose usage event fails to write still leaves no file behind
            IdentificationRefused overBudget = discardStored(methodObserver, STAGING_SPACE, staged,
                    new IdentificationRefused(IdentificationRefused.Reason.BUDGET_EXHAUSTED,
                            over.limitKind().name(), over.resetAt()));
            throw refuse(identifyObserver, request.naturalist(), "withinBudget", overBudget);
        } catch (RuntimeException e) {
            methodObserver.noticeError("budgetReserve", e, Handling.RETHROWN);
            throw discardStored(methodObserver, STAGING_SPACE, staged, e);
        }

        Decision decision;
        try {
            decision = decide(request);
        } catch (RuntimeException e) {
            // a vision failure, a reply that does not parse, or a routing defect: the staged photo goes
            methodObserver.noticeError("decide", e, Handling.RETHROWN);
            // the call failed, so the identification is given back
            releaseBudget(methodObserver, request.naturalist(), e);
            throw discardStored(methodObserver, STAGING_SPACE, staged, e);
        }

        return switch (decision) {
            case Discard discard -> {
                // never kept: the staged photo is deleted before anything else sees it
                discardStored(methodObserver, STAGING_SPACE, staged, null);
                IdentificationOutcome.NotKept notKept = discard.notKept();
                identifyObserver.refused(outcomeName(notKept.reason())).observe(Level.INFO);
                yield notKept;
            }
            case Unplaceable unplaceable -> {
                discardStored(methodObserver, STAGING_SPACE, staged, null);
                throw unplaceable(identifyObserver);
            }
            case Route route -> handOff(route.receiver(), route, request, staged);
        };
    }

    /**
     * A working release placed the answer under no receiver's anchor, though the model named one: the model and EOL
     * disagree on what the organism is, so it is refused (ERROR, J2). Returns only for the compiler.
     */
    private static IdentificationRefused unplaceable(MethodObserver methodObserver) {
        IdentificationRefused refused = new IdentificationRefused(IdentificationRefused.Reason.UNPLACEABLE, null, null);
        methodObserver.refused("placeable").throwWhenInvalid(() -> refused);
        return refused;
    }

    /** The name each not-kept outcome is counted under. */
    private static String outcomeName(IdentificationOutcome.Reason reason) {
        return switch (reason) {
            case NOT_FOUND -> "notFound";
            case TOO_MANY -> "tooMany";
            case NO_RECEIVER -> "noReceiver";
            case REVEALS_ADDRESS -> "revealsAddress";
        };
    }

    /** What to do with the staged photo once the model has answered and EOL has placed it. */
    private sealed interface Decision {
    }

    /** Not kept: the outcome to return once the staged photo is deleted. */
    private record Discard(IdentificationOutcome.NotKept notKept) implements Decision {
    }

    /** A working release placed it under no receiver's anchor, though the model named one. */
    private record Unplaceable() implements Decision {
    }

    /**
     * Kept by {@code receiver}. {@code placement} is null when the answer was routed by the model's own names,
     * and {@code exchange} stays open for the receiver's follow-up turn.
     */
    private record Route(IdentificationReceiver<?> receiver, ProposedAnswer answer, @Nullable EolPlacement placement,
                         VisionExchange exchange) implements Decision {
    }

    /**
     * One vision call, the parse, EOL placement and routing. Writes nothing and deletes nothing: the caller acts
     * on the decision.
     */
    private Decision decide(Request request) {
        MethodObserver methodObserver = observer.forMethod("decide");
        Image image = new Image(request.upload().bytes(), request.upload().mediaType());
        List<ReceiverExtras> extras = receivers.stream().flatMap(r -> r.extras().stream()).toList();
        List<String> expertWords = receivers.stream().map(IdentificationReceiver::expertWord).toList();
        ToolSchema tool = IdentificationPrompt.toolSchema(extras);
        String prompt = IdentificationPrompt.systemPrompt(expertWords);
        String asked = IdentificationPrompt.userPrompt(request.target(), request.metadata().location(), request.area());

        // VISION -- the one call per photo
        VisionExchange exchange = ask(methodObserver, image, tool, prompt, asked);
        IdentificationReply reply = IdentificationPrompt.parse(exchange.result());
        methodObserver.state(s -> s.valueObject(reply, "reply")).throwWhenInvalid();

        if (reply.outcome() != IdentificationReply.Outcome.IDENTIFIED) {
            // an address in the photo is the reason shown, whatever else the reply says
            IdentificationOutcome.Reason reason = Boolean.TRUE.equals(reply.revealsAddress()) ? IdentificationOutcome.Reason.REVEALS_ADDRESS
                    : reply.outcome() == IdentificationReply.Outcome.NOT_FOUND ? IdentificationOutcome.Reason.NOT_FOUND
                    : IdentificationOutcome.Reason.TOO_MANY;
            return new Discard(new IdentificationOutcome.NotKept(reason, null, null, reply.addressSeen(),
                    reply.modelNote()));
        }
        ProposedAnswer answer = reply.answer();

        // PLACE -- null when EOL could not be asked. A placement that breaks its own rules is counted and set aside,
        // as if EOL could not be asked: the answer is routed by the model's names, never failed over EOL
        EolPlacement asPlaced = place(answer);
        EolPlacement placement = methodObserver.state(s -> s
                .readModelOrNull(asPlaced, "placement"))
                .observe(Level.WARN)
                .isNotValid() ? null : asPlaced;

        if (Boolean.TRUE.equals(reply.revealsAddress())) {
            // shown once, with EOL's placement, and never handed to a receiver
            return new Discard(new IdentificationOutcome.NotKept(
                    IdentificationOutcome.Reason.REVEALS_ADDRESS, answer, placement, reply.addressSeen(), null));
        }

        // EOL could not decide: nothing placed (every name unknown or ambiguous), so no lineage to read an anchor in
        boolean placed = placement != null && placement.isPlaced();
        if (placement != null) {
            methodObserver.state(s -> s.isTrue(placed, "eolPlaced")).observe(Level.INFO);
        }

        // ROUTE
        Optional<IdentificationReceiver<?>> receiver = ReceiverRouting.route(answer, placed ? placement : null, receivers);
        if (receiver.isEmpty()) {
            if (placed && ReceiverRouting.route(answer, null, receivers).isPresent()) {
                return new Unplaceable();
            }
            return new Discard(new IdentificationOutcome.NotKept(
                    IdentificationOutcome.Reason.NO_RECEIVER, answer, placement, null, null));
        }
        return new Route(receiver.get(), answer, placed ? placement : null, exchange);
    }

    /**
     * Where EOL places the answer: null when no release is imported (WARN) or {@code place} fails (noticed and
     * swallowed); identification never fails because EOL is unavailable.
     */
    private @Nullable EolPlacement place(ProposedAnswer answer) {
        MethodObserver methodObserver = observer.forMethod("place");
        try {
            Optional<EolHierarchyRelease> release = eol.releases().current();
            if (methodObserver.state(s -> s
                    .isPresent(release, "releaseImported"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            return eol.taxa().place(answer.lineage(), release.orElseThrow());
        } catch (RuntimeException e) {
            methodObserver.noticeError("eolPlace", e, Handling.SWALLOWED);
            return null;
        }
    }

    /**
     * Runs the receiver's follow-up turn, {@code prepare} and {@code commit}. The staged photo is deleted when the
     * hand-off ends, kept or failed: a failure propagates, and the photo is never moved. The citations the commit
     * returned are written last, and never fail the identification.
     */
    private <P> IdentificationOutcome handOff(IdentificationReceiver<P> receiver, Route route, Request request,
                                              FileName staged) {
        MethodObserver methodObserver = observer.forMethod("handOff");
        Catalogued returned;
        boolean inFollowUp = false;
        try {
            Instant capturedAt = request.metadata().capturedAt();
            PlacedAnswer placed = new PlacedAnswer(route.answer(), route.placement(), request.naturalist(),
                    request.target(), request.notes(), request.metadata().location(), request.area(),
                    capturedAt != null ? capturedAt : Instant.now());
            methodObserver.state(s -> s.valueObject(placed, "placedAnswer")).throwWhenInvalid();
            inFollowUp = true;
            String followUpReply = followUp(methodObserver, receiver, placed, route.exchange());
            inFollowUp = false;
            P prepared = receiver.prepare(placed, followUpReply);
            returned = receiver.commit(prepared);
        } catch (RuntimeException e) {
            // a follow-up, prepare or commit failure: the staged photo goes, the failure propagates
            methodObserver.noticeError("receiverHandOff", e, Handling.RETHROWN);
            if (inFollowUp) {
                // the second vision turn failed: as for a failed first turn, the identification is given back
                releaseBudget(methodObserver, request.naturalist(), e);
            }
            throw discardStored(methodObserver, STAGING_SPACE, staged, e);
        }
        // the hand-off ended and the name is kept: the staged photo is never needed again
        discardStored(methodObserver, STAGING_SPACE, staged, null);

        // CITE -- the ranks are saved: whatever the receiver returned, citing it never fails the identification
        Catalogued catalogued = PageCataloguer.observed(returned);
        cataloguer.attribute(catalogued.citations());

        boolean disagrees = ReceiverRouting.classDisagrees(route.placement());
        String routingNote = disagrees || receiver.alwaysExplainRouting()
                ? route.answer().routingNote() : null;
        return new IdentificationOutcome.Received(catalogued.landed(), routingNote,
                Boolean.valueOf(route.placement() != null), route.answer().toIdentification());
    }

    /**
     * Gives the naturalist's reserved identification back after a vision turn failed, so only a reply the model gave
     * costs one. A release that fails is counted and carried on {@code failure}, which the caller rethrows.
     */
    private void releaseBudget(MethodObserver methodObserver, NaturalistName naturalist, RuntimeException failure) {
        try {
            budget.release(naturalist);
        } catch (RuntimeException releaseFailure) {
            methodObserver.noticeError("budgetRelease", releaseFailure, Handling.SWALLOWED);
            failure.addSuppressed(releaseFailure);
        }
    }

    /** The first turn. A photo the model's reader cannot read is refused in this domain's own words, not the model's. */
    private VisionExchange ask(MethodObserver methodObserver, Image image, ToolSchema tool, String systemPrompt,
                               String userPrompt) {
        try {
            return visionService.identify(image, tool, systemPrompt, userPrompt);
        } catch (UnreadableImageException unreadable) {
            methodObserver.noticeError("photoRead", unreadable, Handling.WRAPPED);
            throw new UnreadablePhotoException(unreadable.getMessage(), unreadable);
        }
    }

    /** The receiver's second turn on the open exchange, if it asks for one: the model's reply, or null. */
    private static @Nullable String followUp(MethodObserver methodObserver, IdentificationReceiver<?> receiver,
                                             PlacedAnswer placed, VisionExchange exchange) {
        Optional<FollowUpTurn> turn = receiver.followUp(placed);
        if (turn.isEmpty()) {
            return null;
        }
        FollowUpTurn followUp = turn.get();
        methodObserver.state(s -> s.valueObject(followUp, "followUpTurn")).throwWhenInvalid();
        FollowUpTurn.ToolSchemaText next = followUp.nextTool();
        VisionExchange second = exchange.respond(followUp.toolResultJson(),
                new ToolSchema(next.name(), next.description(), next.parametersJson()));
        return second.result().argumentsJson();
    }

    /**
     * Deletes a stored photo for an identification that was not kept, was refused or failed, and returns
     * {@code failure} for the caller to throw (null when there is none). A delete that fails is counted and
     * carried on {@code failure}, since a file left behind fills the disk.
     */
    private <E extends RuntimeException> E discardStored(MethodObserver methodObserver, String space,
                                                         FileName stored, @Nullable E failure) {
        try {
            imageStore.delete(space, stored);
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            if (failure != null) {
                failure.addSuppressed(deleteFailure);
            }
        }
        return failure;
    }
}
