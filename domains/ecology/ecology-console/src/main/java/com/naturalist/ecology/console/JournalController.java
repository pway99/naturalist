package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.Named;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.ConditionQuery;
import com.naturalist.ecology.journal.Conditions;
import com.naturalist.ecology.journal.AlreadyIdentifiedException;
import com.naturalist.ecology.journal.EntryNotFoundException;
import com.naturalist.ecology.journal.Found;
import com.naturalist.ecology.journal.IdentifyRow;
import com.naturalist.ecology.journal.Interaction;
import com.naturalist.ecology.journal.InteractionKind;
import com.naturalist.ecology.journal.JournalCommand;
import com.naturalist.ecology.journal.JournalConditions;
import com.naturalist.ecology.journal.JournalCursor;
import com.naturalist.ecology.journal.JournalEntityCollections.PendingIdentificationCollection;
import com.naturalist.ecology.journal.JournalEntry;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.JournalTimeline;
import com.naturalist.ecology.journal.LookedWhere;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.ParticipantCandidate;
import com.naturalist.ecology.journal.ParticipantQuery;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import com.naturalist.ecology.journal.Pattern;
import com.naturalist.ecology.journal.PatternQuery;
import com.naturalist.ecology.journal.PatternSubject;
import com.naturalist.ecology.journal.PendingIdentification;
import com.naturalist.ecology.journal.PhotoShare;
import com.naturalist.ecology.journal.ShareStatus;
import com.naturalist.ecology.journal.ShareSubjectRemovedException;
import com.naturalist.ecology.journal.TooManyPendingIdentificationsException;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.ecology.journal.Story;
import com.naturalist.ecology.journal.UnknownParticipantException;
import com.naturalist.ecology.journal.UnknownZoneException;
import com.naturalist.ecology.journal.Stakeout;
import com.naturalist.ecology.journal.StakeoutFind;
import com.naturalist.ecology.journal.StakeoutInfo;
import com.naturalist.ecology.journal.StakeoutTarget;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.CorrectionLinks;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.propertyeditors.CustomCollectionEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A naturalist's private journal: the dated list, the sighting, stakeout and story pages with their forms, the photo
 * upload, the patterns over their own entries, and the participant picker the forms use.
 *
 * <p>Everything here is the signed-in naturalist's own. Every page and POST that takes an id reads it through
 * an owner-scoped query or a command that checks the owner, and a missing id and another naturalist's id are
 * answered by the same {@code 404} page with the same body: it names nothing, and no refusal's constraint
 * name is ever sent to the client. Reads of the journal never throw: a failed condition lookup is counted and the
 * page shows no conditions.
 */
@Controller
@RequestMapping("/journal")
public class JournalController {

    /** The longest "looking for" hint the new-sighting form shows; a longer one is dropped. */
    private static final int LOOKING_FOR_MAX = 120;

    private static final Observer observer = Observer.forClass(JournalController.class);

    /** Written by the app's NaturalistHeaderInterceptor (same literal, by convention). */
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";
    /** Whether the signed-in naturalist holds VISION, written by the same interceptor (same literal, by convention). */
    private static final String HAS_VISION_ATTRIBUTE = "naturalist.hasVision";
    /** The flash attribute that carries an identification's routing note to the sighting page, never the URL. */
    static final String ROUTED_ATTRIBUTE = "routed";
    /** The flash attribute that marks an identification EOL could not check, so the model's own names placed it. */
    static final String NOT_CHECKED_ATTRIBUTE = "routedNotCheckedAgainstEol";
    /** The flash attribute that marks an identification just submitted, for {@code /journal} to say so. */
    static final String SUBMITTED_ATTRIBUTE = "submitted";
    private static final String CSRF_PARAM_ATTRIBUTE = "naturalistCsrfParam";
    private static final String CSRF_TOKEN_ATTRIBUTE = "naturalistCsrfToken";

    /** How many entries one page of {@code /journal} shows, across all three kinds. */
    static final int LIST_PAGE_SIZE = PageRequest.console(0).pageSize();

    /** The most photos one new sighting takes. */
    static final int MAX_PHOTOS = 10;

    /** The most participants the picker offers at once. */
    static final int PICKER_LIMIT = 10;

    /** The longest search term the picker passes to the catalogue; anything longer is cut. */
    static final int PICKER_QUERY_LIMIT = 100;

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter FIELD = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.ENGLISH);
    private static final String GENERIC_REFUSAL = "That could not be saved. Check the fields and try again.";
    private static final String IDENTIFY_PHOTO_UNUSABLE =
            "That file is not a JPEG, PNG or WebP photo under 20 MB.";
    private static final String NO_IDENTIFY_PHOTO = "Choose a photo to identify.";
    private static final String STORE_BUSY = "The photo store is busy. Wait a moment and try again.";
    private static final String IDENTIFY_WITH_PHOTOS =
            "Add other photos once the identification has finished: choose only the photo to identify.";
    /** Why Try again was refused, by the {@code error} value the retry redirects to the request page with. */
    private static final Map<String, String> RETRY_ERRORS = Map.of(
            "target", "Say what to identify, in at most " + IdentifyRow.MAX_TARGET_LENGTH + " characters.",
            "unusable", IDENTIFY_PHOTO_UNUSABLE,
            "waiting", JournalIdentifyWords.TOO_MANY_WAITING,
            "busy", STORE_BUSY,
            "photo", "Choose a new photo to identify: the old one was deleted because it could show where someone "
            + "lives.",
            "refused", GENERIC_REFUSAL,
            "vision", JournalIdentifyWords.NEEDS_VISION);
    private static final String ALREADY_IDENTIFIED =
            "This sighting already has an identification from a photo. Search for the other organisms.";

    /**
     * What a refusal to drop an organism a photo is submitted or shared for adds: the way to move it instead. An organism
     * is never left without one, so removing it stays refused.
     */
    static final String USE_CORRECT = "Use \"Correct the identification\" to move it to another organism.";

    /** The sighting page's error for correction links that are not one EOL page and web addresses. */
    private static final String CORRECT_LINKS_ERROR = "correctLinks";
    /** The sighting page's error for a correction to an EOL page the catalogue refused, with its reason. */
    private static final String CORRECT_REFUSED_ERROR = "correctRefused";
    /** The sighting page's error for an EOL page the organism domain it belongs to could not take. */
    private static final String CORRECT_PAGE_ERROR = "correctPage";
    /** What the sighting page says when the catalogue could not take a page, and no reason says why. */
    private static final String CORRECT_PAGE_TEXT = "The catalogue could not take that EOL page, so nothing was "
            + "changed.";
    /** The longest refusal detail the sighting page's URL carries. */
    private static final int MAX_REFUSAL_WORD = 40;
    /** The sighting page's error for a retag refused because it drops the organism a photo is shared for. */
    private static final String SHARE_KEPT_ERROR = "shareKept";
    /** What the sighting page says for an {@code error}, but for the two it words from the sighting itself. */
    private static final Map<String, String> SIGHTING_ERRORS = Map.of(
            "image", "That photo could not be read, so it was not added.",
            "busy", "The photo store is busy. Wait a moment and try again.",
            "tags", "Those tags could not be saved: an organism is no longer in this sighting.",
            "share", "That photo could not be shared for that organism.",
            "correct", "That correction could not be saved: choose an organism from the catalogue other than the "
            + "one you are correcting.",
            "correctFailed", "The correction could not finish. Try it again: it picks up where it stopped.",
            CORRECT_LINKS_ERROR, "That correction could not be saved: give exactly one EOL page (its address or "
            + "number), then any other sources as web addresses, one per line, ten links at most.",
            CORRECT_PAGE_ERROR, CORRECT_PAGE_TEXT);
    /** The longest page a share form may send the naturalist back to. */
    private static final int MAX_BACK_LENGTH = 512;
    /** A path on this site: one leading slash (never two, which a browser reads as another host), then path characters. */
    private static final java.util.regex.Pattern LOCAL_PATH =
            java.util.regex.Pattern.compile("/(?!/)[A-Za-z0-9/_.~%-]*(\\?[A-Za-z0-9=&_.~%-]*)?");

    /** What a zone is called when its name cannot be read: never its raw id. */
    private static final String UNKNOWN_ZONE = "Unknown zone";
    /** What an entry shows for a zone that exists but is no longer shared with its viewer: never the name. */
    private static final String ZONE_NOT_SHARED = "A zone no longer shared with you";
    /** What a sub-zone of such a zone adds to its own name, in the zone's wording. */
    private static final String SUB_ZONE_NOT_SHARED = " (in a zone no longer shared with you)";
    /** The new stakeout form's action: the only stakeout form that offers to add a zone. */
    private static final String NEW_STAKEOUT = "/journal/stakeouts/new";
    /** The new zone stakeout form's action. */
    private static final String NEW_ZONE_STAKEOUT = "/journal/stakeouts/zone/new";

    private final JournalQuery journalQuery;
    private final JournalCommand journalCommand;
    private final ConditionQuery conditionQuery;
    private final PatternQuery patternQuery;
    private final ParticipantQuery participantQuery;
    private final ImageStore imageStore;
    private final ParticipantRefCodec codec;
    private final ZoneQuery zoneQuery;
    private final IdentificationCommand identificationCommand;

    JournalController(JournalQuery journalQuery, JournalCommand journalCommand, ConditionQuery conditionQuery,
                      PatternQuery patternQuery, ParticipantQuery participantQuery, ImageStore imageStore,
                      ParticipantRefCodec codec,
                      ZoneQuery zoneQuery, IdentificationCommand identificationCommand) {
        this.journalQuery = journalQuery;
        this.journalCommand = journalCommand;
        this.conditionQuery = conditionQuery;
        this.patternQuery = patternQuery;
        this.participantQuery = participantQuery;
        this.imageStore = imageStore;
        this.codec = codec;
        this.zoneQuery = zoneQuery;
        this.identificationCommand = identificationCommand;
    }

    // ---- the list ------------------------------------------------------------------------------------------

    @GetMapping
    String list(@RequestParam(name = "before", required = false) @Nullable String before,
                @RequestParam(name = "beforeId", required = false) @Nullable String beforeId, HttpServletRequest request,
                Model model) {
        MethodObserver methodObserver = observer.forMethod("list");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        JournalCursor linked = JournalForms.cursor(before, beforeId);
        // a position no link of ours names is counted, and the newest page is shown
        JournalCursor cursor = methodObserver.arguments(i -> i
                .criteriaOrNull(linked, "before"))
                .observe(Level.INFO)
                .whenValid(() -> linked)
                .otherwise(() -> null);
        JournalTimeline timeline = journalQuery.timeline().page(me.get(), cursor, LIST_PAGE_SIZE);
        List<JournalViews.Row> rows = List.of();
        String olderHref = "";
        if (!methodObserver.state(i -> i
                .notNull(timeline, "timeline")
                .whenNotNull(timeline, t -> t
                        .notNull(timeline.entries(), "entries")))
                .observe(Level.WARN).isNotValid()) {
            List<JournalEntry> entries = timeline.entries().stream()
                    .filter(methodObserver.validState(Level.WARN, (s, e) -> s.observable(e, "entry")))
                    .toList();
            Map<ZoneId, String> names = zoneNames(methodObserver, me.get(), entries.stream()
                    .map(JournalController::namedZone)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet()));
            rows = entries.stream()
                    .map(entry -> row(entry, names))
                    .toList();
            JournalCursor older = timeline.older();
            // an invalid cursor, or one that is not the page's last entry, is counted and leaves out the older link
            if (older != null && !methodObserver.state(i -> i
                    .criteriaOrNull(older, "older")
                    .isTrue(older.equals(timeline.lastPosition()), "olderIsLastPosition"))
                    .observe(Level.WARN).isNotValid()) {
                olderHref = "/journal?before=" + URLEncoder.encode(older.at().toString(), StandardCharsets.UTF_8)
                        + "&beforeId=" + older.tieBreak();
            }
        }
        boolean submitted = Boolean.TRUE.equals(model.getAttribute(SUBMITTED_ATTRIBUTE));
        model.addAttribute("journal", new JournalViews.JournalPage(rows, cursor != null, olderHref,
                submitted ? JournalIdentifyWords.SUBMITTED : "", pendingRows(methodObserver, me.get())));
        chrome(model, request);
        return "ecology/journal";
    }

    // ---- identification requests ---------------------------------------------------------------------------

    /** The viewer's own identification requests, newest first, one page: the lines above the journal's rows. */
    private List<JournalViews.PendingRow> pendingRows(MethodObserver methodObserver, NaturalistName viewer) {
        PendingIdentificationCollection requests =
                journalQuery.identifications().forNaturalist(viewer, PageRequest.console(0));
        // a stored request that fails its rules is counted and left out; the journal still shows
        return methodObserver
                .validState(requests, "requests", Level.WARN, (s, pending) -> s.namedEntity(pending, "request"))
                .map(pending -> new JournalViews.PendingRow(requestLine(pending), requestHref(pending.id())))
                .toList();
    }

    /**
     * One request: its status, the photo, the model's words, and Try again and Discard. {@code limit} is the rate
     * filter's ({@code RATE}), {@code error} why Try again was refused ({@link #RETRY_ERRORS}); another value is a
     * hand-edited or stale link, counted and left out.
     */
    @GetMapping("/identifications/{id}")
    String identification(@PathVariable(required = false) PendingIdentificationId id,
                          @RequestParam(name = "limit", required = false) @Nullable String limit,
                          @RequestParam(name = "error", required = false) @Nullable String error,
                          HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("identification");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<PendingIdentification> found = ownRequest(methodObserver, me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        // a link's ?limit= is the endpoint's own: a stale or hand-edited one is counted here and shows no notice
        List<String> limitNotice = methodObserver.arguments(i -> i
                .isTrue(limit == null || JournalIdentifyWords.RATE.equals(limit), "limit"))
                .observe(Level.INFO)
                .whenValid(() -> JournalIdentifyWords.limitNotice(limit))
                .otherwise(List::of);
        List<String> errors = List.of();
        if (error != null && !methodObserver.arguments(i -> i
                .isTrue(RETRY_ERRORS.containsKey(error), "error"))
                .observe(Level.INFO)
                .isNotValid()) {
            errors = List.of(RETRY_ERRORS.get(error));
        }
        return requestPage(found.get(), errors, limitNotice, request, model);
    }

    /**
     * Try again: the request goes back to waiting with {@code target}, reusing its stored photo, or {@code photo} in its
     * place (required once the photo was deleted for showing an address). Submitted, it lands on {@code /journal} with
     * the notice; refused, back on the request page with why ({@code ?error=}), so a refusal reads the request no more
     * than the command did. A photo the store cannot use is refused before the command runs, with the request page and
     * a 422, so that page is the one read of the request. A missing request and another naturalist's are the same 404.
     */
    @PostMapping("/identifications/{id}/retry")
    String retryIdentification(@PathVariable(required = false) PendingIdentificationId id,
                               @RequestParam(name = "target", required = false) @Nullable String target,
                               @RequestParam(name = "photo", required = false) @Nullable MultipartFile photo,
                               HttpServletRequest request, HttpServletResponse response,
                               RedirectAttributes redirectAttributes, Model model) {
        MethodObserver methodObserver = observer.forMethod("retryIdentification");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        // identifying again needs VISION, as the sighting form's identify row does; nothing is read or queued
        if (!hasVision(request)) {
            methodObserver.refused("mayIdentify")
                    .observe(Level.INFO);
            return retryRefused(id, "vision");
        }
        // the words are checked before anything is read or queued
        if (methodObserver.arguments(i -> i
                .notBlank(target, "target")
                .whenNotNull(target, c -> c
                        .maxLength(target.strip(), IdentifyRow.MAX_TARGET_LENGTH, "target")))
                .observe(Level.INFO)
                .isNotValid()) {
            return retryRefused(id, "target");
        }
        ImageUpload upload = null;
        if (photo != null && !photo.isEmpty()) {
            // the store's checks run here, before the command: a refused photo shows the request page with a 422
            Readied readied = ready(methodObserver, photo, "photo");
            if (readied.upload() == null) {
                return retryPhotoRefused(methodObserver, me.get(), id, request, response, model);
            }
            upload = readied.upload();
        }
        try {
            journalCommand.identifications().retry(me.get(), id, target, upload);
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (TooManyPendingIdentificationsException tooMany) {
            // counted where it was thrown; nothing was queued
            methodObserver.refused("pendingWithinLimit").observe(Level.INFO);
            return retryRefused(id, "waiting");
        } catch (ImageRefusedException unstorable) {
            // the store refused the stripped copy of a photo it took above (counted there): nothing was queued, and the
            // page is shown by a redirect, since the command already read the request
            methodObserver.refused("photoStorable").observe(Level.INFO);
            return retryRefused(id, "unusable");
        } catch (BulkheadFullException busy) {
            // the store's write cap is full: nothing was queued, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return retryRefused(id, "busy");
        } catch (InvariantViolationException refused) {
            // counted where it was thrown: still waiting, or no photo to identify and none given; violation names are
            // scoped (<command>.retry.photoGiven), so the tail is matched
            methodObserver.refused("retryAccepted").observe(Level.INFO);
            boolean photoMissing = refused.violations().stream()
                    .anyMatch(violation -> violation.name().endsWith(".photoGiven"));
            return retryRefused(id, photoMissing ? "photo" : "refused");
        } catch (RuntimeException failure) {
            if (!storeTimedOut(failure)) {
                methodObserver.noticeError("identificationRetry", failure, Handling.RETHROWN);
                throw failure;
            }
            // the store's write took too long (counted by the timeout): nothing was queued, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return retryRefused(id, "busy");
        }
        return submitted(redirectAttributes);
    }

    /** Discard: the request and its photo go; the journal again. A missing request and another's are the same 404. */
    @PostMapping("/identifications/{id}/discard")
    String discardIdentification(@PathVariable(required = false) PendingIdentificationId id,
                                 HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("discardIdentification");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        try {
            journalCommand.identifications().discard(me.get(), id);
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        }
        return "redirect:/journal";
    }

    /**
     * The tile of a request's photo, to its owner alone and never cached anywhere. A malformed id, another naturalist's
     * request, a request whose photo is gone and a missing file are the same uncached 404; a full read cap is a 503.
     */
    @GetMapping("/identifications/{id}/tile")
    ResponseEntity<Resource> identificationTile(@PathVariable(required = false) PendingIdentificationId id,
                                                HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("identificationTile");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty() || unreadable(methodObserver, id, "id")) {
            return uncachedNotFound();
        }
        Optional<PendingIdentification> own = ownRequest(methodObserver, me.get(), id);
        if (own.isEmpty()) {
            // a missing request and another's: counted by the read
            return uncachedNotFound();
        }
        FileName photo = own.get().photo();
        // the viewer's own request whose photo showed an address keeps none
        if (methodObserver.state(s -> s.notNull(photo, "photoPresent")).observe(Level.INFO).isNotValid()) {
            return uncachedNotFound();
        }
        Optional<StoredImage> found;
        try {
            found = imageStore.read(JournalSettings.PENDING_PHOTO_SPACE, photo, ImageVariant.TILE);
        } catch (BulkheadFullException busy) {
            // the store's read cap is full: the browser retries this one tile
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "1")
                    .cacheControl(CacheControl.noStore())
                    .build();
        }
        if (methodObserver.state(s -> s.isPresent(found, "fileFound")).observe(Level.WARN).isNotValid()) {
            return uncachedNotFound();
        }
        StoredImage stored = found.get();
        if (methodObserver.state(s -> s.valueObject(stored, "stored")).observe(Level.WARN).isNotValid()) {
            return uncachedNotFound();
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(stored.mediaType());
        } catch (InvalidMediaTypeException unparsable) {
            methodObserver.noticeError("mediaTypeParse", unparsable, Handling.SWALLOWED);
            return uncachedNotFound();
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(stored.size())
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(new InputStreamResource(() -> {
                    try {
                        return stored.content().open();
                    } catch (IOException unopened) {
                        // the photo went between the lookup and the stream: counted before Spring answers 500
                        methodObserver.noticeError("streamOpen", unopened, Handling.RETHROWN);
                        throw unopened;
                    }
                }));
    }

    /** The viewer's own request; empty for a missing one and another's alike, and (counted) for one failing its rules. */
    private Optional<PendingIdentification> ownRequest(MethodObserver methodObserver, NaturalistName viewer,
                                                       PendingIdentificationId id) {
        return journalQuery.identifications().forNaturalistAndId(viewer, id)
                .filter(methodObserver.validState(Level.WARN, (s, pending) -> s.namedEntity(pending, "request")));
    }

    /** The request page again with a 422, saying the new photo cannot be used; nothing was queued. */
    private String retryPhotoRefused(MethodObserver methodObserver, NaturalistName viewer, PendingIdentificationId id,
                                     HttpServletRequest request, HttpServletResponse response, Model model) {
        Optional<PendingIdentification> found = ownRequest(methodObserver, viewer, id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        return requestPage(found.get(), List.of(RETRY_ERRORS.get("unusable")), List.of(), request, model);
    }

    /** Back to the request page, saying why Try again was refused. */
    private static String retryRefused(PendingIdentificationId id, String error) {
        return "redirect:" + requestHref(id) + "?error=" + error;
    }

    private String requestPage(PendingIdentification pending, List<String> errors, List<String> notices,
                               HttpServletRequest request, Model model) {
        String href = requestHref(pending.id());
        PendingIdentification.Answer answer = pending.answer();
        PendingIdentification.Failure failure = pending.failure();
        String sentence = answer != null ? JournalIdentifyWords.notKept(answer, pending.target())
                : failure != null ? JournalIdentifyWords.failure(failure) : "";
        model.addAttribute("page", new JournalViews.RequestPage(pending.target(), requestLine(pending), sentence,
                answer == null ? null : JournalIdentifyWords.answer(answer),
                pending.photo() == null ? "" : href + "/tile", !pending.waiting(), pending.photo() == null,
                href + "/retry", href + "/discard", List.copyOf(errors), List.copyOf(notices)));
        chrome(model, request);
        return "ecology/identification";
    }

    /** A request's line as {@code /journal} and its page word it. */
    private static String requestLine(PendingIdentification pending) {
        return pending.waiting() ? JournalIdentifyWords.waiting(pending.target())
                : JournalIdentifyWords.settledLine(pending);
    }

    private static String requestHref(PendingIdentificationId id) {
        return "/journal/identifications/" + NamedValues.value(id);
    }

    /** An uncached 404: the same answer for every photo the viewer may not see here. */
    private static ResponseEntity<Resource> uncachedNotFound() {
        return ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build();
    }

    // ---- sightings -----------------------------------------------------------------------------------------

    @GetMapping("/sightings/new")
    String newSighting(@RequestParam(name = "zone", required = false) @Nullable String zone,
                       @RequestParam(name = "organism", required = false) @Nullable String organism,
                       @RequestParam(name = "limit", required = false) @Nullable String limit,
                       @RequestParam(name = "lookingFor", required = false) @Nullable String lookingFor,
                       HttpServletRequest request, Model model) {
        MethodObserver methodObserver = observer.forMethod("newSighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        // a link's ?limit= is the endpoint's own: a stale or hand-edited one is counted here and shows no notice
        List<String> limitNotice = methodObserver.arguments(i -> i
                .isTrue(limit == null || JournalIdentifyWords.RATE.equals(limit), "limit"))
                .observe(Level.INFO)
                .whenValid(() -> JournalIdentifyWords.limitNotice(limit))
                .otherwise(List::of);
        model.addAttribute("form", new JournalViews.SightingForm("/journal/sightings/new", "Record a sighting",
                "/journal", FIELD.format(ZonedDateTime.now(JournalSettings.GARDEN)),
                prefilled(methodObserver, organism), List.of(),
                places(me.get(), preselected(methodObserver, me.get(), zone), "", null, true), "", kinds(),
                limitNotice, true, hasVision(request), ""));
        model.addAttribute("lookingFor", lookingFor(methodObserver, lookingFor));
        chrome(model, request);
        return "ecology/sightingForm";
    }

    /**
     * What the naturalist set out to find, as the relationship graph named an organism not catalogued yet; only a hint
     * above the form, never a participant. Blank is none; an overlong one is the caller's input, counted at INFO and
     * dropped.
     */
    private @Nullable String lookingFor(MethodObserver methodObserver, @Nullable String lookingFor) {
        if (methodObserver.arguments(i -> i
                .whenNotNull(lookingFor, c -> c.maxLength(lookingFor, LOOKING_FOR_MAX, "lookingFor")))
                .observe(Level.INFO)
                .isNotValid()) {
            return null;
        }
        return lookingFor == null || lookingFor.isBlank() ? null : lookingFor.strip();
    }

    /**
     * The one Search row a new sighting starts with when a page sent its organism ({@code domain|rank|name}), or none
     * when it sent none. A value that names no catalogue entry is the caller's input: counted at INFO, and the form
     * starts empty, as without one.
     */
    private List<JournalViews.ParticipantRow> prefilled(MethodObserver methodObserver, @Nullable String organism) {
        if (organism == null || organism.isBlank()) {
            return List.of();
        }
        EntityRef ref = refOf(organism);
        String encoded = ref == null ? null : encode(ref);
        if (methodObserver.arguments(i -> i
                .valueObject(ref, "organism")
                .notNull(encoded, "organismKnown"))
                .observe(Level.INFO)
                .isNotValid()) {
            return List.of();
        }
        return List.of(new JournalViews.ParticipantRow(encoded, pretty(ref), "", ""));
    }

    /**
     * Keeps a text whole when its field was posted once. Spring would split it at its commas into several rows, so the
     * life stage "egg, larva" of a single organism would arrive as two.
     */
    @InitBinder({"sightingForm", "stakeoutForm", "storyForm"})
    void keepCommas(WebDataBinder binder) {
        observer.arguments("keepCommas", i -> i
                .notNull(binder, "binder"))
                .throwWhenInvalid();
        binder.registerCustomEditor(List.class, new CustomCollectionEditor(List.class));
    }

    @PostMapping("/sightings/new")
    String recordSighting(JournalForms.SightingForm form,
                          @RequestParam(name = "photos", required = false) @Nullable List<MultipartFile> photos,
                          @RequestParam(name = "identifyPhoto", required = false) @Nullable MultipartFile identifyPhoto,
                          HttpServletRequest request, HttpServletResponse response, Model model,
                          RedirectAttributes redirectAttributes) {
        MethodObserver methodObserver = observer.forMethod("recordSighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        // a file input with nothing chosen still posts one empty part
        List<MultipartFile> chosen = photos == null ? List.of() : photos.stream().filter(part -> !part.isEmpty()).toList();
        boolean vision = hasVision(request);
        SightingFormAgain again = (errors, searchAgain) -> sightingFormAgain(form, withPhotoHint(errors, chosen),
                "/journal/sightings/new", "Record a sighting", "/journal", true, request, response, model, null,
                me.get(), vision, searchAgain);
        JournalForms.Parsed<JournalForms.SightingInput> parsed = form.read(this::refOf);
        List<String> errors = new ArrayList<>(parsed.errors());
        if (methodObserver.state(i -> i.atMost(chosen.size(), MAX_PHOTOS, "photosWithinCap"))
                .observe(Level.INFO)
                .isNotValid()) {
            errors.add("Choose at most " + MAX_PHOTOS + " photos.");
        }
        identifyRefusals(methodObserver, form, identifyPhoto, vision ? null : JournalIdentifyWords.NEEDS_VISION,
                errors);
        // a sighting to be identified is written later, so it has nothing to attach other photos to yet
        boolean identifying = parsed.value() != null && parsed.value().identify() != null;
        if (methodObserver.state(i -> i.isTrue(!identifying || chosen.isEmpty(), "noPhotosWhileIdentifying"))
                .observe(Level.INFO)
                .isNotValid()) {
            errors.add(IDENTIFY_WITH_PHOTOS);
        }
        // every check is made before the identification is submitted, so a mistake never queues one
        if (fieldsRefused || formRefused(methodObserver, errors)) {
            return again.show(errors, false);
        }
        JournalForms.SightingInput input = parsed.value();
        JournalForms.IdentifyInput identify = input.identify();
        SightingId id;
        try {
            methodObserver.state(s -> s
                    .request(input, "input"))
                    .throwWhenInvalid();
            if (identify == null) {
                id = journalCommand.sightings().record(me.get(), input.participants(), input.interactions(),
                        input.observedOn(), input.zone(), input.subZone(), input.notes());
            } else {
                IdentifyRow row = identifyRow(methodObserver, identify, identifyPhoto);
                if (row == null) {
                    return again.show(List.of(IDENTIFY_PHOTO_UNUSABLE), false);
                }
                journalCommand.sightings().recordIdentified(me.get(), input.participants(), input.interactions(),
                        input.observedOn(), input.zone(), input.subZone(), null, input.notes(), row);
                return submitted(redirectAttributes);
            }
        } catch (TooManyPendingIdentificationsException tooMany) {
            // counted where it was thrown; nothing was saved
            methodObserver.refused("pendingWithinLimit").observe(Level.INFO);
            return again.show(List.of(JournalIdentifyWords.TOO_MANY_WAITING), false);
        } catch (ImageRefusedException unusable) {
            // the store could not keep the photo to identify (counted there): nothing was saved
            methodObserver.refused("photoStorable").observe(Level.INFO);
            return again.show(List.of(IDENTIFY_PHOTO_UNUSABLE), false);
        } catch (BulkheadFullException busy) {
            // the store's write cap is full: nothing was saved, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return again.show(List.of(STORE_BUSY), false);
        } catch (UnknownParticipantException unknown) {
            // counted where it was thrown; the naturalist is told in words, never by constraint name
            methodObserver.refused("participantsCatalogued").observe(Level.INFO);
            return again.show(List.of("An organism in the sighting is not in the catalogue."), false);
        } catch (UnknownZoneException unknown) {
            methodObserver.refused("zoneKnown").observe(Level.INFO);
            return again.show(List.of(JournalForms.UNKNOWN_ZONE_REFUSAL), false);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown
            methodObserver.refused("sightingAccepted").observe(Level.WARN);
            return again.show(List.of(GENERIC_REFUSAL), false);
        } catch (RuntimeException failure) {
            if (!storeTimedOut(failure)) {
                methodObserver.noticeError("sightingRecord", failure, Handling.RETHROWN);
                throw failure;
            }
            // the store's write took too long (counted by the timeout): nothing was saved, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return again.show(List.of(STORE_BUSY), false);
        }
        // the sighting is kept whatever happens to its photos: each is read only now, after the form was accepted
        List<ImageUpload> usable = new ArrayList<>();
        for (MultipartFile photo : chosen) {
            Readied readied = ready(methodObserver, photo, "photos");
            if (readied.upload() != null) {
                usable.add(readied.upload());
            }
        }
        if (methodObserver.state(s -> s
                .entityId(id, "id"))
                .observe(Level.WARN)
                .isNotValid()) {
            return "redirect:/journal";
        }
        String back = "redirect:/journal/sightings/" + NamedValues.value(id);
        int stored = 0;
        if (!usable.isEmpty()) {
            try {
                stored = journalCommand.photos().addAll(me.get(), id, usable).size();
            } catch (EntryNotFoundException none) {
                // counted where it was thrown; impossible straight after recording: every photo is reported skipped
                methodObserver.noticeError("photosAddAll", none, Handling.SWALLOWED);
                return back + "?skipped=" + chosen.size() + "&sent=" + chosen.size();
            }
        }
        int skipped = chosen.size() - stored;
        return skipped == 0 ? back : back + "?skipped=" + skipped + "&sent=" + chosen.size();
    }

    private static List<String> withPhotoHint(List<String> errors, List<MultipartFile> chosen) {
        if (chosen.isEmpty()) {
            return errors;
        }
        List<String> hinted = new ArrayList<>(errors);
        hinted.add("Choose the photos again.");
        return hinted;
    }

    @GetMapping("/sightings/{id}")
    String sighting(@PathVariable(required = false) SightingId id, @RequestParam(name = "error", required = false) @Nullable String error,
                    @RequestParam(name = "skipped", required = false) @Nullable String skipped,
                    @RequestParam(name = "sent", required = false) @Nullable String sent,
                    @RequestParam(name = "photo", required = false) @Nullable SightingPhotoId keptPhoto,
                    @RequestParam(name = "reason", required = false) @Nullable String reason,
                    @RequestParam(name = "detail", required = false) @Nullable String detail,
                    HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("sighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Sighting> found = journalQuery.sightings().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Sighting sighting = found.get();
        if (unusable(methodObserver, sighting, "sighting")) {
            return notFound(response);
        }
        // a stale or hand-edited ?error= is counted here and shows no message
        String known = methodObserver.arguments(i -> i
                .isTrue(error == null || SIGHTING_ERRORS.containsKey(error) || SHARE_KEPT_ERROR.equals(error)
                        || CORRECT_REFUSED_ERROR.equals(error), "error"))
                .observe(Level.INFO)
                .whenValid(() -> error)
                .otherwise(() -> null);
        List<SightingPhoto> sightingPhotos = journalQuery.photos().forSightings(Set.of(id)).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "photo")))
                .toList();
        List<JournalViews.PhotoTile> photos = sightingPhotos.stream()
                .map(photo -> photoTile(id, photo, sighting.participants()))
                .toList();
        // one read of every participant's ancestors, at most one call per organism domain
        Map<EntityRef, List<EntityRef>> ancestors = participantQuery.ancestors(sighting.participants().stream()
                .map(Participant::subject)
                .collect(Collectors.toSet()));
        List<JournalViews.SightingParticipant> participants = sighting.participants().stream()
                .map(participant -> new JournalViews.SightingParticipant(participantLine(participant),
                        photosShowing(participant, sightingPhotos, photos), encode(participant.subject()),
                        correctChoices(ancestors.getOrDefault(participant.subject(), List.of()))))
                .toList();
        List<JournalViews.Link> stories = journalQuery.stories().forSighting(id).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "story")))
                .map(story -> new JournalViews.Link(story.title(), "/journal/stories/" + NamedValues.value(story.id())))
                .toList();
        List<JournalViews.InteractionLine> interactions = sighting.interactions().stream()
                .map(interaction -> new JournalViews.InteractionLine(pretty(interaction.subject()),
                        interaction.kind().label(), pretty(interaction.object())))
                .toList();
        model.addAttribute("sighting", new JournalViews.SightingPage(NamedValues.value(id).toString(), when(sighting.observedOn()),
                participants, interactions,
                namedPlace(methodObserver, me.get(), sighting.zone(), sighting.subZone()),
                sighting.notes(), conditionsBox(methodObserver, conditionsOf(sighting, null).of(id)), photos, stories,
                SHARE_KEPT_ERROR.equals(known) ? shareKeptText(methodObserver, sightingPhotos, keptPhoto)
                        : CORRECT_REFUSED_ERROR.equals(known) ? correctRefusedText(methodObserver, reason, detail)
                        : errorText(known, skippedNoteFor(methodObserver, skipped, sent))));
        chrome(model, request);
        return "ecology/sighting";
    }

    @GetMapping("/sightings/{id}/edit")
    String editSightingForm(@PathVariable(required = false) SightingId id,
                            @RequestParam(name = "limit", required = false) @Nullable String limit,
                            HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("editSightingForm");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Sighting> found = journalQuery.sightings().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Sighting sighting = found.get();
        if (unusable(methodObserver, sighting, "sighting")) {
            return notFound(response);
        }
        List<JournalViews.ParticipantRow> participants = sighting.participants().stream()
                .map(participant -> new JournalViews.ParticipantRow(encode(participant.subject()),
                        pretty(participant.subject()),
                        participant.count() == null ? "" : participant.count().toString(),
                        participant.stage() == null ? "" : participant.stage()))
                .toList();
        List<JournalViews.InteractionRow> interactions = sighting.interactions().stream()
                .map(interaction -> new JournalViews.InteractionRow(encode(interaction.subject()),
                        interaction.kind().name(), encode(interaction.object())))
                .toList();
        // a link's ?limit= is the endpoint's own: a stale or hand-edited one is counted here and shows no notice
        List<String> limitNotice = methodObserver.arguments(i -> i
                .isTrue(limit == null || JournalIdentifyWords.RATE.equals(limit), "limit"))
                .observe(Level.INFO)
                .whenValid(() -> JournalIdentifyWords.limitNotice(limit))
                .otherwise(List::of);
        model.addAttribute("form", new JournalViews.SightingForm("/journal/sightings/" + NamedValues.value(id) + "/edit",
                "Edit this sighting", "/journal/sightings/" + NamedValues.value(id),
                FIELD.format(sighting.observedOn().atZone(JournalSettings.GARDEN)), participants, interactions,
                places(me.get(), zoneText(sighting.zone()),
                        sighting.subZone() == null ? "" : NamedValues.value(sighting.subZone()), sighting.zone(),
                        false),
                sighting.notes() == null ? "" : sighting.notes(), kinds(), limitNotice, false,
                hasVision(request) && sighting.identification() == null, ""));
        chrome(model, request);
        return "ecology/sightingForm";
    }

    @PostMapping("/sightings/{id}/edit")
    String correctSighting(@PathVariable(required = false) SightingId id, JournalForms.SightingForm form,
                           @RequestParam(name = "identifyPhoto", required = false) @Nullable MultipartFile identifyPhoto,
                           HttpServletRequest request, HttpServletResponse response, Model model,
                           RedirectAttributes redirectAttributes) {
        MethodObserver methodObserver = observer.forMethod("correctSighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        String action = "/journal/sightings/" + NamedValues.value(id) + "/edit";
        String cancel = "/journal/sightings/" + NamedValues.value(id);
        boolean vision = hasVision(request);
        // a stored sighting that is not well formed is counted here, when the form first reads it
        StoredSighting stored = new StoredSighting(me.get(), id,
                methodObserver.validState(Level.WARN, (s, sighting) -> s.namedEntity(sighting, "storedSighting")));
        SightingFormAgain again = (errors, searchAgain) -> sightingFormAgain(form, errors, action,
                "Edit this sighting", cancel, false, request, response, model, stored.zone(), me.get(),
                vision && stored.unidentified(), searchAgain);
        JournalForms.Parsed<JournalForms.SightingInput> parsed = form.read(this::refOf);
        List<String> errors = new ArrayList<>(parsed.errors());
        identifyRefusals(methodObserver, form, identifyPhoto, vision ? null : JournalIdentifyWords.NEEDS_VISION,
                errors);
        if (fieldsRefused || formRefused(methodObserver, errors)) {
            return again.show(errors, false);
        }
        JournalForms.SightingInput input = parsed.value();
        JournalForms.IdentifyInput identify = input.identify();
        // the command's own read of the sighting is kept, so a form shown again does not read it a second time
        UnaryOperator<Sighting> change = previous -> stored.seen(previous)
                .withParticipants(input.participants())
                .withInteractions(input.interactions())
                .withObservedOn(input.observedOn())
                .withZone(input.zone())
                .withSubZone(input.subZone())
                .withNotes(input.notes());
        try {
            // the command loads the sighting once, checks its owner and applies the change
            if (identify == null) {
                journalCommand.sightings().correct(me.get(), id, change);
                return "redirect:" + cancel;
            }
            IdentifyRow row = identifyRow(methodObserver, identify, identifyPhoto);
            if (row == null) {
                return again.show(List.of(IDENTIFY_PHOTO_UNUSABLE), false);
            }
            journalCommand.sightings().correctIdentified(me.get(), id, change, row);
            return submitted(redirectAttributes);
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (AlreadyIdentifiedException identified) {
            // counted where it was thrown: the form offered no toggle, so the post was not the form's; nothing changed
            methodObserver.refused("notYetIdentified").observe(Level.INFO);
            return again.show(List.of(ALREADY_IDENTIFIED), true);
        } catch (TooManyPendingIdentificationsException tooMany) {
            // counted where it was thrown; nothing was changed
            methodObserver.refused("pendingWithinLimit").observe(Level.INFO);
            return again.show(List.of(JournalIdentifyWords.TOO_MANY_WAITING), false);
        } catch (ImageRefusedException unusable) {
            // the store could not keep the photo to identify (counted there): nothing was changed
            methodObserver.refused("photoStorable").observe(Level.INFO);
            return again.show(List.of(IDENTIFY_PHOTO_UNUSABLE), false);
        } catch (BulkheadFullException busy) {
            // the store's write cap is full: nothing was changed, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return again.show(List.of(STORE_BUSY), false);
        } catch (UnknownParticipantException unknown) {
            methodObserver.refused("participantsCatalogued").observe(Level.INFO);
            return again.show(List.of("An organism in the sighting is not in the catalogue."), false);
        } catch (UnknownZoneException unknown) {
            methodObserver.refused("zoneKnown").observe(Level.INFO);
            return again.show(List.of(JournalForms.UNKNOWN_ZONE_REFUSAL), false);
        } catch (ShareSubjectRemovedException kept) {
            // counted where it was thrown: the correction drops an organism a photo is submitted or shared for
            methodObserver.refused("shareSubjectKept").observe(Level.INFO);
            return again.show(List.of(shareKeptByCorrection(stored, input.participants())), false);
        } catch (InvariantViolationException refused) {
            methodObserver.refused("correctionAccepted").observe(Level.WARN);
            return again.show(List.of(GENERIC_REFUSAL), false);
        } catch (RuntimeException failure) {
            if (!storeTimedOut(failure)) {
                methodObserver.noticeError("sightingCorrect", failure, Handling.RETHROWN);
                throw failure;
            }
            // the store's write took too long (counted by the timeout): nothing was changed, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return again.show(List.of(STORE_BUSY), false);
        }
    }

    /**
     * Whether the photo store's write timed out: the resilience adapter's timeout exception is its own, so it is known
     * by the {@link TimeoutException} it carries as a cause.
     */
    private static boolean storeTimedOut(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }

    /**
     * Why a correction was refused for dropping an organism a photo is submitted or shared for. The command's own read of
     * the sighting says which participants the form removed; one removed is named, and nothing more is read.
     */
    private static String shareKeptByCorrection(StoredSighting stored, List<Participant> kept) {
        Set<EntityRef> keptSubjects = kept.stream().map(Participant::subject).collect(Collectors.toSet());
        List<EntityRef> removed = stored.read().map(Sighting::participants).orElse(List.of()).stream()
                .map(Participant::subject)
                .filter(subject -> !keptSubjects.contains(subject))
                .toList();
        return removed.size() == 1
                ? "A photo of this sighting is submitted or shared for " + pretty(removed.getFirst())
                + ", so the sighting keeps it. " + USE_CORRECT
                : "A photo of this sighting is submitted or shared for an organism you removed, so the sighting keeps it. "
                + USE_CORRECT;
    }

    // ---- identifying a participant from a photo ------------------------------------------------------------

    /** Shows the sighting form again, {@code 422}, with the posted values and {@code errors}. */
    @FunctionalInterface
    private interface SightingFormAgain {

        /** {@code searchAgain} switches the identify row back to Search: the sighting may not be identified again. */
        String show(List<String> errors, boolean searchAgain);
    }

    /**
     * The viewer's own stored sighting, read at most once per request, for the edit form shown again: the zone it
     * labels, and whether a row may still identify. A correction hands over the command's own read through
     * {@link #seen}, so the form does not read the sighting a second time. {@code wellFormed} is the endpoint's own
     * check, so a stored sighting that is not well formed is counted under the endpoint that showed the form.
     */
    private final class StoredSighting {

        private final Predicate<Sighting> wellFormed;
        private final NaturalistName viewer;
        private final SightingId id;
        private @Nullable Sighting sighting;
        private boolean read;
        private boolean invalid;

        StoredSighting(NaturalistName viewer, SightingId id, Predicate<Sighting> wellFormed) {
            observer.arguments("constructor", i -> i
                    .entityName(viewer, "viewer")
                    .entityId(id, "id")
                    .notNull(wellFormed, "wellFormed"))
                    .throwWhenInvalid();
            this.wellFormed = wellFormed;
            this.viewer = viewer;
            this.id = id;
        }

        private Sighting seen(Sighting stored) {
            sighting = stored;
            read = true;
            return stored;
        }

        Optional<Sighting> read() {
            if (!read) {
                sighting = journalQuery.sightings().forNaturalistAndId(viewer, id).orElse(null);
                read = true;
                if (sighting != null && !wellFormed.test(sighting)) {
                    invalid = true;
                }
            }
            return Optional.ofNullable(sighting);
        }

        @Nullable
        ZoneId zone() {
            return read().map(Sighting::zone).orElse(null);
        }

        /** Whether the sighting carries no identification yet, so a row may still identify from a photo. */
        boolean unidentified() {
            return read().map(stored -> !invalid && stored.identification() == null).orElse(false);
        }
    }

    /**
     * Adds to {@code errors} why the form's identify row cannot run, before anything is read or spent: {@code cannot}
     * says why this naturalist may not identify here (counted at WARN: the form offered no toggle), else a missing
     * photo.
     */
    private static void identifyRefusals(MethodObserver methodObserver, JournalForms.SightingForm form,
                                         @Nullable MultipartFile photo, @Nullable String cannot, List<String> errors) {
        if (!form.identifies()) {
            return;
        }
        if (cannot != null) {
            methodObserver.refused("mayIdentify")
                    .observe(Level.INFO);
            errors.add(cannot);
            return;
        }
        if (photo == null || photo.isEmpty()) {
            errors.add(NO_IDENTIFY_PHOTO);
        }
    }

    /** The identify row with its photo read and checked, or null when the photo cannot be used (counted there). */
    private @Nullable IdentifyRow identifyRow(MethodObserver methodObserver, JournalForms.IdentifyInput identify,
                                              @Nullable MultipartFile photo) {
        if (photo == null) {
            return null;
        }
        Readied readied = ready(methodObserver, photo, "identifyPhoto");
        if (readied.upload() == null) {
            return null;
        }
        IdentifyRow row = IdentifyRow.of(readied.upload(), identify.target(), identify.count(), identify.stage());
        methodObserver.state(s -> s
                .valueObject(row, "row"))
                .throwWhenInvalid();
        return row;
    }

    /** A submitted identification: to the journal, with the notice that it was submitted. */
    private static String submitted(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(SUBMITTED_ATTRIBUTE, true);
        return "redirect:/journal";
    }

    /**
     * Corrects one participant's identification: {@code from} becomes {@code to} everywhere in the viewer's sighting, and
     * a photo shared for it moves with it (the command's {@code correctIdentification}). Both are posted
     * {@code domain|rank|name}s the page wrote. Instead of {@code to}, the naturalist may give {@code links}: one EOL
     * page and any other sources, one per line; the page's rank is catalogued first when no organism domain holds it
     * yet (which needs VISION and charges one identification), and the links are cited for it. A refused correction
     * comes back to the sighting page as {@code ?error=correct}, or with why the links or the page were refused; one
     * that failed part way, as {@code ?error=correctFailed}, which the same correction finishes. A missing sighting
     * and another naturalist's are the same 404.
     */
    @PostMapping("/sightings/{id}/correct")
    String correctIdentification(@PathVariable(required = false) SightingId id,
                                 @RequestParam(name = "from", required = false) @Nullable String from,
                                 @RequestParam(name = "to", required = false) @Nullable String to,
                                 @RequestParam(name = "links", required = false) @Nullable String links,
                                 HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("correctIdentification");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String back = "redirect:/journal/sightings/" + NamedValues.value(id);
        EntityRef fromRef = from == null ? null : refOf(from);
        boolean byLinks = links != null && !links.isBlank();
        if (byLinks) {
            // one form posts an organism, the other links: a post with both is not one the page wrote
            if (methodObserver.arguments(a -> a
                    .isTrue(to == null || to.isBlank(), "toOrLinks"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                return back + "?error=correct";
            }
            return correctToPage(methodObserver, me.get(), id, fromRef, links, hasVision(request), back, response);
        }
        EntityRef toRef = to == null || to.isBlank() ? null : refOf(to);
        // the page posts only organisms it wrote; nothing chosen in the picker posts an empty one
        if (methodObserver.arguments(i -> i
                .valueObject(fromRef, "from")
                .valueObject(toRef, "to"))
                .observe(Level.INFO)
                .isNotValid()) {
            return back + "?error=correct";
        }
        return corrected(methodObserver, me.get(), id, fromRef, toRef, back, response);
    }

    /**
     * Corrects {@code from} to the rank the EOL page in {@code links} lands on. The journal asks the catalogue for that
     * rank only once it has read the viewer's own sighting and found {@code from} in it, so a correction it refuses
     * never creates a rank or charges the naturalist.
     */
    private String correctToPage(MethodObserver methodObserver, NaturalistName viewer, SightingId id,
                                 @Nullable EntityRef from, String links, boolean visionEntitled, String back,
                                 HttpServletResponse response) {
        if (methodObserver.arguments(i -> i
                .valueObject(from, "from"))
                .observe(Level.INFO)
                .isNotValid()) {
            return back + "?error=correct";
        }
        // a typo in the naturalist's links is expected traffic: answered here, counted at INFO, before parse (B1)
        Set<String> broken = CorrectionLinks.brokenRules(links);
        if (methodObserver.arguments(i -> CorrectionLinks.RULES.forEach(rule -> i
                .isTrue(!broken.contains(rule), rule)))
                .observe(Level.INFO)
                .isNotValid()) {
            return back + "?error=" + CORRECT_LINKS_ERROR;
        }
        CorrectionLinks parsed;
        try {
            parsed = CorrectionLinks.parse(links);
        } catch (InvariantViolationException refused) {
            // the backstop, counted where it was thrown: text the check above passed that parse still refuses
            methodObserver.refused("linksAccepted").observe(Level.WARN);
            return back + "?error=" + CORRECT_LINKS_ERROR;
        }
        if (methodObserver.arguments(i -> i
                .valueObject(parsed, "links"))
                .observe(Level.WARN)
                .isNotValid()) {
            return back + "?error=" + CORRECT_LINKS_ERROR;
        }
        Landing landing = new Landing(viewer, parsed, visionEntitled);
        try {
            journalCommand.sightings().correctIdentification(viewer, id, from, landing);
            return back;
        } catch (IdentificationRefused refused) {
            // counted where it was thrown: an unknown page, a rank not identified to, outside the app's organisms,
            // VISION or the budget
            methodObserver.refused("pageAccepted").observe(Level.INFO);
            return back + "?error=" + CORRECT_REFUSED_ERROR + "&reason=" + refused.reason().name()
                    + (refusalWord(refused.detail()) ? "&detail=" + refused.detail() : "");
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown: the organism domain could not take the page, or the journal refused the
            // correction (not a participant, the same organism); nothing was written
            methodObserver.refused("correctionAccepted").observe(Level.INFO);
            return back + "?error=" + (landing.failedInside() ? CORRECT_PAGE_ERROR : "correct");
        } catch (RuntimeException failed) {
            // the catalogue or the journal failed part way (counted there): the same page again picks up the rank the
            // catalogue holds by then, and finishes the move
            methodObserver.noticeError("correctIdentification", failed, Handling.SWALLOWED);
            return back + "?error=correctFailed";
        }
    }

    /**
     * The catalogue's rank for a correction's EOL page, asked by the journal once it has checked the correction. It
     * remembers whether a failure came from the catalogue, so the page can say which refused.
     */
    private final class Landing implements Supplier<EntityRef> {

        private final NaturalistName viewer;
        private final CorrectionLinks links;
        private final boolean visionEntitled;
        private boolean asked;
        private boolean answered;

        private Landing(NaturalistName viewer, CorrectionLinks links, boolean visionEntitled) {
            this.viewer = viewer;
            this.links = links;
            this.visionEntitled = visionEntitled;
        }

        @Override
        public EntityRef get() {
            asked = true;
            EntityRef landed = identificationCommand.catalogue(viewer, links, visionEntitled);
            answered = true;
            return landed;
        }

        /** Whether the catalogue was asked and did not answer: whatever was thrown came from it. */
        boolean failedInside() {
            return asked && !answered;
        }
    }

    /** The journal's correction of {@code from} to {@code to}, answered as the sighting page or why it was refused. */
    private String corrected(MethodObserver methodObserver, NaturalistName viewer, SightingId id, EntityRef fromRef,
                             EntityRef toRef, String back, HttpServletResponse response) {
        try {
            journalCommand.sightings().correctIdentification(viewer, id, fromRef, toRef);
            return back;
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown: not a participant, the same organism, or one the catalogue does not hold
            methodObserver.refused("correctionAccepted").observe(Level.INFO);
            return back + "?error=correct";
        } catch (RuntimeException failed) {
            // an organism domain or the journal failed part way (counted there): the same correction finishes the move
            methodObserver.noticeError("correctIdentification", failed, Handling.SWALLOWED);
            return back + "?error=correctFailed";
        }
    }

    /**
     * Whether a refusal's detail may ride in the sighting page's URL: one word of letters and underscores, as a budget's
     * limit kind and EOL's rank names are.
     */
    private static boolean refusalWord(@Nullable String detail) {
        return detail != null && !detail.isEmpty() && detail.length() <= MAX_REFUSAL_WORD
                && detail.chars().allMatch(c -> (c < 128 && Character.isLetter(c)) || c == '_');
    }

    /**
     * The sentence for a correction the catalogue refused, from the reason and detail its redirect carried. They are the
     * caller's input: a reason a correction is never refused for, or a detail that is not one word, is counted at INFO
     * and the page shows the general sentence, or the reason's sentence without the detail.
     */
    private static String correctRefusedText(MethodObserver methodObserver, @Nullable String reason,
                                             @Nullable String detail) {
        Optional<IdentificationRefused.Reason> known = Arrays.stream(IdentificationRefused.Reason.values())
                .filter(candidate -> candidate != IdentificationRefused.Reason.UNPLACEABLE)
                .filter(candidate -> candidate.name().equals(reason))
                .findFirst();
        String shownDetail = methodObserver.arguments(a -> a
                .isTrue(detail, JournalController::refusalWord, "detail"))
                .observe(Level.INFO)
                .whenValid(() -> detail)
                .otherwise(() -> null);
        return methodObserver.arguments(i -> i
                .isPresent(known, "reason"))
                .observe(Level.INFO)
                .whenValid(() -> JournalIdentifyWords.refusal(known.get(), shownDetail, ""))
                .otherwise(() -> CORRECT_PAGE_TEXT);
    }

    @PostMapping("/sightings/{id}/delete")
    String deleteSighting(@PathVariable(required = false) SightingId id, HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("deleteSighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        try {
            journalCommand.sightings().delete(me.get(), id);
            return "redirect:/journal";
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        }
    }

    // ---- sighting photos -----------------------------------------------------------------------------------

    @PostMapping("/sightings/{id}/photos")
    String addPhoto(@PathVariable(required = false) SightingId id, @RequestParam("image") MultipartFile imageFile,
                    HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("addPhoto");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String back = "/journal/sightings/" + NamedValues.value(id);
        try {
            return switch (addOne(methodObserver, me.get(), id, imageFile)) {
                case ADDED -> "redirect:" + back;
                case UNREADABLE -> "redirect:" + back + "?error=image";
                case REFUSED -> photoRefused(id, response, model, request);
                case BUSY -> "redirect:" + back + "?error=busy";
            };
        } catch (EntryNotFoundException none) {
            // counted where it was thrown
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        }
    }

    /** What became of one uploaded photo. */
    enum PhotoOutcome {
        /** Stored. */
        ADDED,
        /** The multipart body could not be read. */
        UNREADABLE,
        /** Not a usable JPEG, PNG or WebP, or the store refused it. */
        REFUSED,
        /** The store's write cap was full. */
        BUSY
    }

    /**
     * Reads one uploaded photo and stores it on the sighting. Every failure is noticed here; the caller only decides
     * how to tell the naturalist. A missing sighting is the command's {@link EntryNotFoundException}, left to the caller.
     */
    private PhotoOutcome addOne(MethodObserver methodObserver, NaturalistName me, SightingId id, MultipartFile imageFile) {
        Readied readied = ready(methodObserver, imageFile, "imageFile");
        if (readied.upload() == null) {
            return readied.outcome();
        }
        try {
            journalCommand.photos().add(me, id, readied.upload());
        } catch (ImageRefusedException unstorable) {
            // the store refused the photo's body (counted there): nothing is stored
            methodObserver.refused("photoStorable").observe(Level.INFO);
            return PhotoOutcome.REFUSED;
        } catch (BulkheadFullException busy) {
            // the store's write cap is full: nothing is stored, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return PhotoOutcome.BUSY;
        }
        return PhotoOutcome.ADDED;
    }

    /** An upload ready to store, or why it is not (then {@code upload} is null and {@code outcome} says why). */
    private record Readied(@Nullable ImageUpload upload, PhotoOutcome outcome) {
    }

    /** Reads and checks one uploaded photo without touching the journal; {@code argument} names it in the endpoint. */
    private Readied ready(MethodObserver methodObserver, MultipartFile imageFile, String argument) {
        byte[] bytes;
        try {
            bytes = imageFile.getBytes();
        } catch (IOException unreadable) {
            // the multipart body could not be read: nothing is stored, the naturalist tries again
            methodObserver.noticeError("multipartRead", unreadable, Handling.SWALLOWED);
            return new Readied(null, PhotoOutcome.UNREADABLE);
        }
        ImageUpload upload = ImageUpload.of(bytes);
        if (methodObserver.arguments(i -> i
                .valueObject(upload, argument))
                .observe(Level.INFO)
                .isNotValid()) {
            // not a JPEG, PNG or WebP, or oversize: nothing is stored
            return new Readied(null, PhotoOutcome.REFUSED);
        }
        try {
            imageStore.requireStorable(upload);
        } catch (InvariantViolationException unstorable) {
            // a valid format the store cannot use (undecodable, or a declared pixel bomb): nothing is stored
            methodObserver.refused("uploadStorable").observe(Level.INFO);
            return new Readied(null, PhotoOutcome.REFUSED);
        }
        return new Readied(upload, PhotoOutcome.ADDED);
    }

    @PostMapping("/sightings/{id}/photos/{photoId}/delete")
    String removePhoto(@PathVariable(required = false) SightingId id, @PathVariable(required = false) SightingPhotoId photoId,
                       HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("removePhoto");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        if (unreadable(methodObserver, photoId, "photoId")) {
            return notFound(response);
        }
        try {
            journalCommand.photos().remove(me.get(), photoId);
            return "redirect:/journal/sightings/" + NamedValues.value(id);
        } catch (EntryNotFoundException none) {
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        }
    }

    @PostMapping("/sightings/{id}/photos/{photoId}/tags")
    String tagPhoto(@PathVariable(required = false) SightingId id, @PathVariable(required = false) SightingPhotoId photoId,
                    @RequestParam(name = "shows", required = false) @Nullable List<String> shows,
                    HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("tagPhoto");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (methodObserver.arguments(i -> i.entityId(id, "id").entityId(photoId, "photoId"))
                .observe(Level.INFO).isNotValid()) {
            return notFound(response);
        }
        String back = "redirect:/journal/sightings/" + NamedValues.value(id);
        List<EntityRef> refs = new ArrayList<>();
        for (String encoded : shows == null ? List.<String>of() : shows) {
            EntityRef ref = refOf(encoded);
            if (methodObserver.arguments(i -> i.valueObject(ref, "shows")).observe(Level.INFO).isNotValid()) {
                // a value that names no organism: the form posts only values this page wrote
                return back + "?error=tags";
            }
            refs.add(ref);
        }
        try {
            journalCommand.photos().tag(me.get(), id, photoId, refs);
            return back;
        } catch (EntryNotFoundException none) {
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (ShareSubjectRemovedException kept) {
            // counted where it was thrown: the tags would drop the organism the photo is submitted or shared for
            methodObserver.refused("shareSubjectKept").observe(Level.INFO);
            return back + "?error=" + SHARE_KEPT_ERROR + "&photo=" + NamedValues.value(photoId);
        } catch (InvariantViolationException notParticipants) {
            // counted where it was thrown: a tag that is not a participant of the sighting
            methodObserver.refused("tagsAreParticipants").observe(Level.INFO);
            return back + "?error=tags";
        }
    }

    /**
     * Submits the viewer's photo for review, to appear on the public page of {@code subject} (a posted
     * {@code domain|rank|name}), an organism the photo shows; then back to {@code back}, the page the form was on. A
     * missing photo and another naturalist's are the same 404. A refusal (the photo does not show the organism, or is
     * already under review or shared) is counted where it was thrown, and the sighting page says it could not be shared.
     * Nothing is published until a reviewer approves it. A {@code back} that is not a path on this site, or a subject
     * that names no organism, is the caller's input: counted at INFO.
     */
    @PostMapping("/photos/{id}/share")
    String sharePhoto(@PathVariable(required = false) SightingPhotoId id,
                      @RequestParam(name = "subject", required = false) @Nullable String subject,
                      @RequestParam(name = "back", required = false) @Nullable String back,
                      HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("sharePhoto");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        // the form posts the page it was on; anything that is not a path here goes to the journal instead
        String home = back == null || methodObserver.arguments(i -> i
                .isTrue(isLocalPath(back), "backIsLocal"))
                .observe(Level.INFO)
                .isNotValid() ? "/journal" : back;
        EntityRef subjectRef = subject == null ? null : refOf(subject);
        if (methodObserver.arguments(i -> i
                .valueObject(subjectRef, "subject"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:" + withShareError(home);
        }
        try {
            journalCommand.photos().submit(me.get(), id, subjectRef);
            return "redirect:" + home;
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown: the photo does not show the organism, or is under review or shared already
            methodObserver.refused("shareAccepted").observe(Level.INFO);
            return "redirect:" + withShareError(home);
        }
    }

    /** Whether {@code path} is a plain path on this site: one leading slash, and only URL-safe path and query characters. */
    private static boolean isLocalPath(String path) {
        return path.length() <= MAX_BACK_LENGTH && LOCAL_PATH.matcher(path).matches();
    }

    /** The sighting page a share was refused from, with the share error; any other page as it is. */
    private static String withShareError(String home) {
        return home.startsWith("/journal/sightings/") && home.indexOf('?') < 0 ? home + "?error=share" : home;
    }

    // ---- stakeouts -------------------------------------------------------------------------------------------

    @GetMapping("/stakeouts/new")
    String newStakeout(@RequestParam(name = "zone", required = false) @Nullable String zone,
                       HttpServletRequest request, Model model) {
        MethodObserver methodObserver = observer.forMethod("newStakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        model.addAttribute("form", new JournalViews.StakeoutForm(NEW_STAKEOUT, "Record a stakeout", "/journal",
                FIELD.format(ZonedDateTime.now(JournalSettings.GARDEN)), "10", new JournalViews.ParticipantRow("", "", "", ""),
                List.of(), places(me.get(), preselected(methodObserver, me.get(), zone), "", null, true), "", kinds(),
                List.of()));
        chrome(model, request);
        return "ecology/stakeoutForm";
    }

    @PostMapping("/stakeouts/new")
    String recordStakeout(JournalForms.StakeoutForm form, HttpServletRequest request,
                          HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("recordStakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        JournalForms.Parsed<JournalForms.StakeoutInput> parsed = form.read(this::refOf);
        if (fieldsRefused || formRefused(methodObserver, parsed.errors())) {
            return stakeoutFormAgain(form, parsed.errors(), NEW_STAKEOUT, "Record a stakeout", "/journal", request, response,
                    model, null, me.get());
        }
        JournalForms.StakeoutInput input = parsed.value();
        try {
            StakeoutInfo info = StakeoutInfo.of(me.get(), input.target(), input.startedOn(), input.duration(),
                    input.zone(), input.subZone(), null, input.notes());
            Stakeout stakeout = Stakeout.of(info, input.findsOf(info.id()));
            methodObserver.state(s -> s
                    .aggregate(stakeout, "stakeout"))
                    .throwWhenInvalid();
            StakeoutId id = journalCommand.stakeouts().record(me.get(), stakeout);
            return "redirect:/journal/stakeouts/" + NamedValues.value(id);
        } catch (UnknownParticipantException unknown) {
            methodObserver.refused("participantsCatalogued").observe(Level.INFO);
            return stakeoutFormAgain(form, List.of("An organism in the stakeout is not in the catalogue."),
                    NEW_STAKEOUT, "Record a stakeout", "/journal", request, response, model, null, me.get());
        } catch (UnknownZoneException unknown) {
            methodObserver.refused("zoneKnown").observe(Level.INFO);
            return stakeoutFormAgain(form, List.of(JournalForms.UNKNOWN_ZONE_REFUSAL),
                    NEW_STAKEOUT, "Record a stakeout", "/journal", request, response, model, null, me.get());
        } catch (InvariantViolationException refused) {
            methodObserver.refused("stakeoutAccepted").observe(Level.WARN);
            return stakeoutFormAgain(form, List.of(GENERIC_REFUSAL), NEW_STAKEOUT, "Record a stakeout", "/journal", request,
                    response, model, null, me.get());
        }
    }

    @GetMapping("/stakeouts/zone/new")
    String newZoneStakeout(@RequestParam(name = "zone", required = false) @Nullable String zone,
                           HttpServletRequest request, Model model) {
        MethodObserver methodObserver = observer.forMethod("newZoneStakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        model.addAttribute("form", new JournalViews.ZoneStakeoutView(NEW_ZONE_STAKEOUT, "Watch a place", "/journal",
                FIELD.format(ZonedDateTime.now(JournalSettings.GARDEN)), "10", List.of(JournalViews.SpottedRow.BLANK),
                places(me.get(), preselected(methodObserver, me.get(), zone), "", null, true), "", wheres(),
                List.of()));
        chrome(model, request);
        return "ecology/zoneStakeoutForm";
    }

    @PostMapping("/stakeouts/zone/new")
    String recordZoneStakeout(@RequestParam MultiValueMap<String, String> posted, HttpServletRequest request,
                              HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("recordZoneStakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        ZoneStakeoutForm form = ZoneStakeoutForm.of(posted);
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        JournalForms.Parsed<ZoneStakeoutForm.Input> parsed = form.read(this::refOf);
        if (fieldsRefused || formRefused(methodObserver, parsed.errors())) {
            return zoneStakeoutFormAgain(form, parsed.errors(), NEW_ZONE_STAKEOUT, "Watch a place", "/journal",
                    request, response, model, null, me.get());
        }
        ZoneStakeoutForm.Input input = parsed.value();
        try {
            StakeoutInfo info = StakeoutInfo.ofZone(me.get(), input.startedOn(), input.duration(), input.zone(),
                    input.subZone(), input.notes());
            Stakeout stakeout = Stakeout.of(info, input.findsOf(info.id()));
            methodObserver.state(s -> s
                    .aggregate(stakeout, "stakeout"))
                    .throwWhenInvalid();
            StakeoutId id = journalCommand.stakeouts().record(me.get(), stakeout);
            return "redirect:/journal/stakeouts/" + NamedValues.value(id);
        } catch (UnknownParticipantException unknown) {
            methodObserver.refused("participantsCatalogued").observe(Level.INFO);
            return zoneStakeoutFormAgain(form, List.of("An organism in the stakeout is not in the catalogue."),
                    NEW_ZONE_STAKEOUT, "Watch a place", "/journal", request, response, model, null, me.get());
        } catch (UnknownZoneException unknown) {
            methodObserver.refused("zoneKnown").observe(Level.INFO);
            return zoneStakeoutFormAgain(form, List.of(JournalForms.UNKNOWN_ZONE_REFUSAL),
                    NEW_ZONE_STAKEOUT, "Watch a place", "/journal", request, response, model, null, me.get());
        } catch (InvariantViolationException refused) {
            methodObserver.refused("stakeoutAccepted").observe(Level.WARN);
            return zoneStakeoutFormAgain(form, List.of(GENERIC_REFUSAL), NEW_ZONE_STAKEOUT, "Watch a place",
                    "/journal", request, response, model, null, me.get());
        }
    }

    @GetMapping("/stakeouts/{id}")
    String stakeout(@PathVariable(required = false) StakeoutId id, HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("stakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Stakeout> found = journalQuery.stakeouts().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Stakeout stakeout = found.get();
        if (unusable(methodObserver, stakeout, "stakeout")) {
            return notFound(response);
        }
        List<JournalViews.ParticipantLine> found2 = stakeout.finds().stream()
                .map(find -> foundLine(find.found()))
                .toList();
        List<JournalViews.Link> stories = journalQuery.stories().forStakeout(id).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "story")))
                .map(story -> new JournalViews.Link(story.title(), "/journal/stories/" + NamedValues.value(story.id())))
                .toList();
        model.addAttribute("stakeout", new JournalViews.StakeoutPage(NamedValues.value(id).toString(), when(stakeout.startedOn()),
                minutes(stakeout.duration()), targetLine(stakeout.target()), found2,
                namedPlace(methodObserver, me.get(), stakeout.zone(), stakeout.subZone()),
                stakeout.notes(), conditionsBox(methodObserver, conditionsOf(null, stakeout).of(id)), stories));
        chrome(model, request);
        return "ecology/stakeout";
    }

    @GetMapping("/stakeouts/{id}/edit")
    String editStakeoutForm(@PathVariable(required = false) StakeoutId id, HttpServletRequest request, HttpServletResponse response,
                            Model model) {
        MethodObserver methodObserver = observer.forMethod("editStakeoutForm");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Stakeout> found = journalQuery.stakeouts().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Stakeout stakeout = found.get();
        if (unusable(methodObserver, stakeout, "stakeout")) {
            return notFound(response);
        }
        return switch (stakeout.target()) {
            case StakeoutTarget.OfOrganism of ->
                organismStakeoutForm(stakeout, of.participant(), me.get(), request, model);
            case StakeoutTarget.OfZone zone -> zoneStakeoutForm(stakeout, me.get(), request, model);
        };
    }

    /** The edit form of an organism's stakeout, filled with what is stored. */
    private String organismStakeoutForm(Stakeout stakeout, Participant watched, NaturalistName viewer,
                                        HttpServletRequest request, Model model) {
        String page = "/journal/stakeouts/" + NamedValues.value(stakeout.id());
        List<JournalViews.FoundRow> foundRows = stakeout.finds().stream()
                .map(StakeoutFind::found)
                .filter(Found.Visitor.class::isInstance)
                .map(Found.Visitor.class::cast)
                .map(each -> new JournalViews.FoundRow(encode(each.subject()), pretty(each.subject()),
                        each.kind().name(), each.count().toString()))
                .toList();
        model.addAttribute("form", new JournalViews.StakeoutForm(page + "/edit", "Edit this stakeout", page,
                FIELD.format(stakeout.startedOn().atZone(JournalSettings.GARDEN)),
                Long.toString(stakeout.duration().toMinutes()),
                new JournalViews.ParticipantRow(encode(watched.subject()), pretty(watched.subject()), "", ""),
                foundRows, places(viewer, zoneText(stakeout.zone()),
                stakeout.subZone() == null ? "" : NamedValues.value(stakeout.subZone()), stakeout.zone(), false),
                stakeout.notes() == null ? "" : stakeout.notes(), kinds(), List.of()));
        chrome(model, request);
        return "ecology/stakeoutForm";
    }

    /** The edit form of a zone's stakeout, filled with what is stored. */
    private String zoneStakeoutForm(Stakeout stakeout, NaturalistName viewer, HttpServletRequest request,
                                    Model model) {
        String page = "/journal/stakeouts/" + NamedValues.value(stakeout.id());
        List<JournalViews.SpottedRow> spotted = stakeout.finds().stream()
                .map(StakeoutFind::found)
                .filter(Found.Spotted.class::isInstance)
                .map(Found.Spotted.class::cast)
                .map(this::spottedRow)
                .toList();
        model.addAttribute("form", new JournalViews.ZoneStakeoutView(page + "/edit", "Edit this stakeout", page,
                FIELD.format(stakeout.startedOn().atZone(JournalSettings.GARDEN)),
                Long.toString(stakeout.duration().toMinutes()), atLeastOneRow(spotted),
                places(viewer, zoneText(stakeout.zone()),
                        stakeout.subZone() == null ? "" : NamedValues.value(stakeout.subZone()),
                        stakeout.zone(), false),
                stakeout.notes() == null ? "" : stakeout.notes(), wheres(), List.of()));
        chrome(model, request);
        return "ecology/zoneStakeoutForm";
    }

    /** A stored find as a row of the form. An organism the picker cannot name keeps its name, to be picked again. */
    private JournalViews.SpottedRow spottedRow(Found.Spotted spotted) {
        String ref = spotted.subject() == null ? null : encode(spotted.subject());
        return new JournalViews.SpottedRow(spotted.words() == null ? "" : spotted.words(), ref == null ? "" : ref,
                spotted.subject() == null ? "" : pretty(spotted.subject()),
                spotted.where() == null ? "" : spotted.where().name(),
                spotted.count() == null ? "" : spotted.count().toString());
    }

    /** The zone form's handler: a zone stakeout's edit form posts {@code watch=zone}. */
    @PostMapping(path = "/stakeouts/{id}/edit", params = "watch=zone")
    String correctZoneStakeout(@PathVariable(required = false) StakeoutId id,
                               @RequestParam MultiValueMap<String, String> posted, HttpServletRequest request,
                               HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("correctZoneStakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String action = "/journal/stakeouts/" + NamedValues.value(id) + "/edit";
        String cancel = "/journal/stakeouts/" + NamedValues.value(id);
        ZoneStakeoutForm form = ZoneStakeoutForm.of(posted);
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        JournalForms.Parsed<ZoneStakeoutForm.Input> parsed = form.read(this::refOf);
        if (fieldsRefused || formRefused(methodObserver, parsed.errors())) {
            return zoneStakeoutFormAgain(form, parsed.errors(), action, "Edit this stakeout", cancel, request,
                    response, model, storedStakeoutZone(me.get(), id), me.get());
        }
        ZoneStakeoutForm.Input input = parsed.value();
        // the command reads the stakeout itself: its stored zone is kept from that read, for a form shown again
        AtomicReference<ZoneId> storedZone = new AtomicReference<>();
        try {
            journalCommand.stakeouts().correct(me.get(), id, stored -> {
                storedZone.set(stored.zone());
                return stored
                        .withInfo(stored.info()
                                .withTarget(new StakeoutTarget.OfZone())
                                .withStartedOn(input.startedOn())
                                .withDuration(input.duration())
                                .withZone(input.zone())
                                .withSubZone(input.subZone())
                                .withNotes(input.notes()))
                        .withFinds(input.findsOf(stored.id()));
            });
            return "redirect:" + cancel;
        } catch (EntryNotFoundException none) {
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (UnknownParticipantException unknown) {
            methodObserver.refused("participantsCatalogued").observe(Level.INFO);
            return zoneStakeoutFormAgain(form, List.of("An organism in the stakeout is not in the catalogue."), action,
                    "Edit this stakeout", cancel, request, response, model, storedZone.get(), me.get());
        } catch (UnknownZoneException unknown) {
            methodObserver.refused("zoneKnown").observe(Level.INFO);
            return zoneStakeoutFormAgain(form, List.of(JournalForms.UNKNOWN_ZONE_REFUSAL), action,
                    "Edit this stakeout", cancel, request, response, model, storedZone.get(), me.get());
        } catch (InvariantViolationException refused) {
            methodObserver.refused("correctionAccepted").observe(Level.WARN);
            return zoneStakeoutFormAgain(form, List.of(GENERIC_REFUSAL), action, "Edit this stakeout", cancel, request,
                    response, model, storedZone.get(), me.get());
        }
    }

    @PostMapping("/stakeouts/{id}/edit")
    String correctStakeout(@PathVariable(required = false) StakeoutId id, JournalForms.StakeoutForm form,
                           HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("correctStakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String action = "/journal/stakeouts/" + NamedValues.value(id) + "/edit";
        String cancel = "/journal/stakeouts/" + NamedValues.value(id);
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        JournalForms.Parsed<JournalForms.StakeoutInput> parsed = form.read(this::refOf);
        if (fieldsRefused || formRefused(methodObserver, parsed.errors())) {
            return stakeoutFormAgain(form, parsed.errors(), action, "Edit this stakeout", cancel, request, response, model, storedStakeoutZone(me.get(), id), me.get());
        }
        JournalForms.StakeoutInput input = parsed.value();
        // the command reads the stakeout itself: its stored zone is kept from that read, for a form shown again
        AtomicReference<ZoneId> storedZone = new AtomicReference<>();
        try {
            journalCommand.stakeouts().correct(me.get(), id, stored -> {
                storedZone.set(stored.zone());
                return stored
                        .withInfo(stored.info()
                                .withTarget(new StakeoutTarget.OfOrganism(input.target()))
                                .withStartedOn(input.startedOn())
                                .withDuration(input.duration())
                                .withZone(input.zone())
                                .withSubZone(input.subZone())
                                .withNotes(input.notes()))
                        .withFinds(input.findsOf(stored.id()));
            });
            return "redirect:" + cancel;
        } catch (EntryNotFoundException none) {
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (UnknownParticipantException unknown) {
            methodObserver.refused("participantsCatalogued").observe(Level.INFO);
            return stakeoutFormAgain(form, List.of("An organism in the stakeout is not in the catalogue."), action,
                    "Edit this stakeout", cancel, request, response, model, storedZone.get(), me.get());
        } catch (UnknownZoneException unknown) {
            methodObserver.refused("zoneKnown").observe(Level.INFO);
            return stakeoutFormAgain(form, List.of(JournalForms.UNKNOWN_ZONE_REFUSAL), action,
                    "Edit this stakeout", cancel, request, response, model, storedZone.get(), me.get());
        } catch (InvariantViolationException refused) {
            methodObserver.refused("correctionAccepted").observe(Level.WARN);
            return stakeoutFormAgain(form, List.of(GENERIC_REFUSAL), action, "Edit this stakeout", cancel, request,
                    response, model, storedZone.get(), me.get());
        }
    }

    @PostMapping("/stakeouts/{id}/delete")
    String deleteStakeout(@PathVariable(required = false) StakeoutId id, HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("deleteStakeout");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        try {
            journalCommand.stakeouts().delete(me.get(), id);
            return "redirect:/journal";
        } catch (EntryNotFoundException none) {
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        }
    }

    // ---- stories -------------------------------------------------------------------------------------------

    @GetMapping("/stories/new")
    String newStory(HttpServletRequest request, Model model) {
        Optional<NaturalistName> me = currentNaturalist(request);
        if (observer.state("newStory", i -> i.isPresent(me, "signedIn")).observe(Level.INFO).isNotValid()) {
            return LOGIN;
        }
        model.addAttribute("form", storyForm(me.get(), "/journal/stories/new", "Write a story", "/journal", "", "",
                Set.of(), Set.of(), List.of()));
        chrome(model, request);
        return "ecology/storyForm";
    }

    @PostMapping("/stories/new")
    String writeStory(JournalForms.StoryForm form, HttpServletRequest request,
                      HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("writeStory");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        JournalForms.Parsed<JournalForms.StoryInput> parsed = form.read();
        if (fieldsRefused || formRefused(methodObserver, parsed.errors())) {
            return storyFormAgain(me.get(), form, parsed.errors(), "/journal/stories/new", "Write a story", "/journal",
                    request, response, model);
        }
        JournalForms.StoryInput input = parsed.value();
        try {
            methodObserver.state(s -> s
                    .request(input, "input"))
                    .throwWhenInvalid();
            StoryId id = journalCommand.stories().write(me.get(), input.title(), input.body(), input.sightings(),
                    input.stakeouts());
            return "redirect:/journal/stories/" + NamedValues.value(id);
        } catch (EntryNotFoundException unlinked) {
            // a linked entry is missing or not theirs (counted where it was thrown): one answer, in words
            methodObserver.refused("linkedEntriesFound").observe(Level.INFO);
            return storyFormAgain(me.get(), form, List.of("A linked sighting or stakeout is not in your journal."),
                    "/journal/stories/new", "Write a story", "/journal", request, response, model);
        } catch (InvariantViolationException refused) {
            methodObserver.refused("storyAccepted").observe(Level.WARN);
            return storyFormAgain(me.get(), form, List.of(GENERIC_REFUSAL), "/journal/stories/new", "Write a story",
                    "/journal", request, response, model);
        }
    }

    @GetMapping("/stories/{id}")
    String story(@PathVariable(required = false) StoryId id, HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("story");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Story> found = journalQuery.stories().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Story story = found.get();
        if (unusable(methodObserver, story, "story")) {
            return notFound(response);
        }
        // the story's own links, read by id in one select each: an old link is labelled as well as a new one
        Map<SightingId, Sighting> sightings = new HashMap<>();
        journalQuery.sightings().forNaturalistAndIds(me.get(), Set.copyOf(story.sightings())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> sightings.put(each.id(), each));
        Map<StakeoutId, Stakeout> stakeouts = new HashMap<>();
        journalQuery.stakeouts().forNaturalistAndIds(me.get(), Set.copyOf(story.stakeouts())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.aggregate(e, "stakeout")))
                .forEach(each -> stakeouts.put(each.id(), each));
        Map<ZoneId, String> names = zoneNames(methodObserver, me.get(), watchedZones(stakeouts.values().stream()));
        List<JournalViews.Link> sightingLinks = story.sightings().stream()
                .map(each -> new JournalViews.Link(sightings.containsKey(each) ? sightingTitle(sightings.get(each))
                        : "A sighting that is no longer in your journal", "/journal/sightings/" + NamedValues.value(each)))
                .toList();
        List<JournalViews.Link> stakeoutLinks = story.stakeouts().stream()
                .map(each -> new JournalViews.Link(stakeouts.containsKey(each)
                        ? stakeoutTitle(stakeouts.get(each), names)
                        : "A stakeout that is no longer in your journal", "/journal/stakeouts/" + NamedValues.value(each)))
                .toList();
        model.addAttribute("story", new JournalViews.StoryPage(NamedValues.value(id).toString(), story.title(),
                DAY.format(story.writtenOn().atZone(JournalSettings.GARDEN)), story.body(), sightingLinks, stakeoutLinks));
        chrome(model, request);
        return "ecology/story";
    }

    @GetMapping("/stories/{id}/edit")
    String editStoryForm(@PathVariable(required = false) StoryId id, HttpServletRequest request, HttpServletResponse response,
                         Model model) {
        MethodObserver methodObserver = observer.forMethod("editStoryForm");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Story> found = journalQuery.stories().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Story story = found.get();
        if (unusable(methodObserver, story, "story")) {
            return notFound(response);
        }
        model.addAttribute("form", storyForm(me.get(), "/journal/stories/" + NamedValues.value(id) + "/edit",
                "Edit this story", "/journal/stories/" + NamedValues.value(id), story.title(), story.body(),
                Set.copyOf(story.sightings()), Set.copyOf(story.stakeouts()), List.of()));
        chrome(model, request);
        return "ecology/storyForm";
    }

    @PostMapping("/stories/{id}/edit")
    String reviseStory(@PathVariable(required = false) StoryId id, JournalForms.StoryForm form,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("reviseStory");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String action = "/journal/stories/" + NamedValues.value(id) + "/edit";
        String cancel = "/journal/stories/" + NamedValues.value(id);
        boolean fieldsRefused = methodObserver.arguments(i -> i
                .request(form, "form"))
                .observe(Level.INFO)
                .isNotValid();
        JournalForms.Parsed<JournalForms.StoryInput> parsed = form.read();
        if (fieldsRefused || formRefused(methodObserver, parsed.errors())) {
            return storyFormAgain(me.get(), form, parsed.errors(), action, "Edit this story", cancel, request,
                    response, model);
        }
        JournalForms.StoryInput input = parsed.value();
        try {
            journalCommand.stories().revise(me.get(), id, stored -> stored
                    .withTitle(input.title())
                    .withBody(input.body())
                    .withSightings(input.sightings())
                    .withStakeouts(input.stakeouts()));
            return "redirect:" + cancel;
        } catch (EntryNotFoundException none) {
            // the story is not theirs, or a link was tampered with to an entry that is not theirs: one answer,
            // counted where it was thrown
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        } catch (InvariantViolationException refused) {
            methodObserver.refused("revisionAccepted").observe(Level.WARN);
            return storyFormAgain(me.get(), form, List.of(GENERIC_REFUSAL), action, "Edit this story", cancel,
                    request, response, model);
        }
    }

    @PostMapping("/stories/{id}/delete")
    String deleteStory(@PathVariable(required = false) StoryId id, HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("deleteStory");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        try {
            journalCommand.stories().delete(me.get(), id);
            return "redirect:/journal";
        } catch (EntryNotFoundException none) {
            methodObserver.refused("entryFound").observe(Level.INFO);
            return notFound(response);
        }
    }

    // ---- patterns ------------------------------------------------------------------------------------------

    @GetMapping("/patterns")
    String patterns(@RequestParam(name = "subject", required = false) String subject,
                    @RequestParam(name = "kind", required = false) String kind,
                    @RequestParam(name = "object", required = false) String object,
                    HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("patterns");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        // the link's own parts, as sent: a link we did not write is counted, and answered as not found
        if (methodObserver.arguments(i -> i
                .notBlank(subject, "subject")
                .whenNotNull(kind, c -> c.notBlank(kind, "kind"))
                .whenNotNull(object, c -> c.notBlank(object, "object")))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response);
        }
        EntityRef subjectRef = refOf(subject);
        InteractionKind interactionKind = kindOf(kind);
        EntityRef objectRef = object == null ? null : refOf(object);
        boolean between = kind != null || object != null;
        if (methodObserver.state(i -> i
                .isTrue(subjectRef != null, "subjectKnown")
                .isTrue(!between || (interactionKind != null && objectRef != null), "interactionComplete"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response);
        }
        PatternSubject patternSubject = between
                ? new PatternSubject.Between(subjectRef, interactionKind, objectRef)
                : new PatternSubject.Of(subjectRef);
        String title = between
                ? pretty(subjectRef) + " " + interactionKind.label() + " " + pretty(objectRef)
                : pretty(subjectRef);
        Pattern pattern = patternOf(methodObserver, me.get(), patternSubject);
        if (pattern == null) {
            // a read page never throws: the page shows with nothing counted
            model.addAttribute("pattern", new JournalViews.PatternPage(title, false, 0, "", "", List.of(), List.of(),
                    List.of(), List.of(), !between));
            chrome(model, request);
            return "ecology/pattern";
        }
        // the entries behind the counts came with the pattern, newest first: labelled like the rest of the journal
        Map<SightingId, Sighting> sightings = pattern.sightingEntries();
        Map<StakeoutId, Stakeout> stakeouts = pattern.stakeoutEntries();
        Map<ZoneId, String> names = zoneNames(methodObserver, me.get(), watchedZones(stakeouts.values().stream()));
        List<JournalViews.Link> behind = pattern.entries().stream().map(entry -> link(entry, names)).toList();
        model.addAttribute("pattern", new JournalViews.PatternPage(title, pattern.enough(),
                pattern.sightings().size() + pattern.stakeouts().size(), day(pattern.firstSeen()),
                day(pattern.lastSeen()), groupLines(pattern.sightingsBySoil(), sightings),
                groupLines(pattern.sightingsBySoilTemperature(), sightings),
                rateLines(pattern.stakeoutRatesBySoil(), stakeouts, names), behind, !between));
        chrome(model, request);
        return "ecology/pattern";
    }

    /** The pattern, or null when it cannot be read or is not well formed: counted, and the page shows without it. */
    private @Nullable Pattern patternOf(MethodObserver methodObserver, NaturalistName naturalist,
                                        PatternSubject subject) {
        Pattern pattern;
        try {
            pattern = patternQuery.forNaturalist(naturalist, subject);
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("patternLookup", unavailable, Handling.SWALLOWED);
            return null;
        }
        if (methodObserver.state(i -> i.readModel(pattern, "pattern")).observe(Level.WARN).isNotValid()) {
            return null;
        }
        return pattern;
    }

    // ---- the participant picker ----------------------------------------------------------------------------

    /**
     * The catalogue entries matching {@code q} that a participant can be: organisms at any rank, with the
     * reference the forms post back. At most {@value #PICKER_LIMIT} are offered.
     */
    @GetMapping("/participants")
    ResponseEntity<List<JournalViews.ParticipantChoice>> participants(
            @RequestParam(name = "q", required = false) @Nullable String q, HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("participants");
        if (signedIn(methodObserver, request).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore()).build();
        }
        if (q == null || q.isBlank()) {
            return json(List.of());
        }
        String typed = q.strip();
        // a search term is a few words: a longer one is counted and cut
        String term = methodObserver.arguments(i -> i
                .maxLength(typed, PICKER_QUERY_LIMIT, "q"))
                .observe(Level.INFO)
                .whenValid(() -> typed)
                .otherwise(() -> typed.substring(0, PICKER_QUERY_LIMIT));
        List<JournalViews.ParticipantChoice> choices = participantQuery.search(term, PICKER_LIMIT).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.valueObject(e, "candidate")))
                .map(JournalController::choiceOf)
                .toList();
        return json(choices);
    }

    /** The picker's offer for a candidate: its labels and the reference the forms post back. */
    private static JournalViews.ParticipantChoice choiceOf(ParticipantCandidate candidate) {
        EntityRef ref = candidate.ref();
        String value = ref.domain().value() + JournalForms.SEPARATOR + candidate.rank() + JournalForms.SEPARATOR
                + ref.displayLabel();
        return new JournalViews.ParticipantChoice(ref.domain().value(), candidate.rank(), ref.displayLabel(),
                pretty(ref) + " (" + candidate.rank().toLowerCase(Locale.ENGLISH) + ", " + ref.domain().value() + ")",
                value);
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static final String LOGIN = "redirect:/login";

    private static Optional<NaturalistName> currentNaturalist(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank() ? Optional.of(NaturalistName.of(s)) : Optional.empty();
    }

    /**
     * The signed-in naturalist; an anonymous request is counted at INFO and sent to the login page. A name that breaks its
     * rules is our own code's fault: counted at WARN, and the request is treated as not signed in.
     */
    private static Optional<NaturalistName> signedIn(MethodObserver methodObserver, HttpServletRequest request) {
        Optional<NaturalistName> me = currentNaturalist(request);
        methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO);
        return me.filter(methodObserver.validState(Level.WARN, (s, name) -> s.identifier(name, "me")));
    }

    /** Whether the signed-in naturalist may identify from a photo: the interceptor says they hold VISION. */
    private static boolean hasVision(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(HAS_VISION_ATTRIBUTE));
    }

    /** Whether an id from the URL cannot be one: counted at INFO, and the caller answers not found (B1). */
    private static boolean unreadable(MethodObserver methodObserver, EntityId id, String label) {
        return methodObserver.arguments(i -> i.entityId(id, label)).observe(Level.INFO).isNotValid();
    }

    /** Whether a stored entry is not well formed enough to show: counted at WARN, and the caller answers not found. */
    private static boolean unusable(MethodObserver methodObserver, Named<?> entry, String label) {
        return methodObserver.state(i -> i.namedEntity(entry, label)).observe(Level.WARN).isNotValid();
    }

    /** Counts a stakeout that is not well formed, at WARN; true when the page cannot show it. */
    private static boolean unusable(MethodObserver methodObserver, Stakeout stakeout, String label) {
        return methodObserver.state(i -> i.aggregate(stakeout, label)).observe(Level.WARN).isNotValid();
    }

    /** The watched organism's line on a stakeout's page; null for a watched zone, which the place line names. */
    private JournalViews.@Nullable ParticipantLine targetLine(StakeoutTarget target) {
        return switch (target) {
            case StakeoutTarget.OfOrganism of -> participantLine(of.participant());
            case StakeoutTarget.OfZone zone -> null;
        };
    }

    /** One find's line on a stakeout's page. */
    private JournalViews.ParticipantLine foundLine(Found found) {
        return switch (found) {
            case Found.Visitor visitor -> new JournalViews.ParticipantLine(
                    pretty(visitor.subject()) + " " + visitor.kind().label(), visitor.count().toString(), "",
                    patternHref(visitor.subject()));
            case Found.Spotted spotted -> new JournalViews.ParticipantLine(spottedText(spotted),
                    spotted.count() == null ? "" : spotted.count().toString(), "",
                    spotted.subject() == null ? null : patternHref(spotted.subject()));
        };
    }

    /** One find in a journal row's detail. */
    private static String foundDetail(Found found) {
        return switch (found) {
            case Found.Visitor visitor ->
                pretty(visitor.subject()) + " " + visitor.kind().label() + " (" + visitor.count() + ")";
            case Found.Spotted spotted ->
                spottedText(spotted) + (spotted.count() == null ? "" : " × " + spotted.count());
        };
    }

    /** Something spotted: its name then its words in brackets, or its words alone; then where it was. */
    private static String spottedText(Found.Spotted spotted) {
        String what;
        if (spotted.subject() == null) {
            what = spotted.words();
        } else {
            what = spotted.words() == null ? pretty(spotted.subject())
                    : pretty(spotted.subject()) + " (" + spotted.words() + ")";
        }
        return spotted.where() == null ? what : what + ", " + spotted.where().label();
    }

    private static List<JournalViews.Choice> wheres() {
        return Arrays.stream(LookedWhere.values())
                .map(where -> new JournalViews.Choice(where.name(), StringUtils.capitalize(where.label())))
                .toList();
    }

    /** A form opens with a row to type in, with or without the script that adds more. */
    private static List<JournalViews.SpottedRow> atLeastOneRow(List<JournalViews.SpottedRow> rows) {
        return rows.isEmpty() ? List.of(JournalViews.SpottedRow.BLANK) : rows;
    }

    /** The zone an entry's row is worded with: a sighting's, or a watched zone; null for none. */
    private static @Nullable ZoneId namedZone(JournalEntry entry) {
        return switch (entry) {
            case JournalEntry.OfSighting of -> of.sighting().zone();
            case JournalEntry.OfStakeout of -> watchedZone(of.stakeout());
            case JournalEntry.OfStory of -> null;
        };
    }

    /** The zone a stakeout watched, null for an organism's stakeout: its title names no zone. */
    private static @Nullable ZoneId watchedZone(Stakeout stakeout) {
        return stakeout.target() instanceof StakeoutTarget.OfZone ? stakeout.zone() : null;
    }

    /** The zones the titles of these stakeouts name, for the one read of their names. */
    private static Set<ZoneId> watchedZones(Stream<Stakeout> stakeouts) {
        return stakeouts.map(JournalController::watchedZone).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /** Counts a form the naturalist must fix, at INFO; true when it has to be shown again. */
    private static boolean formRefused(MethodObserver methodObserver, List<String> errors) {
        return methodObserver.state(i -> i
                .isTrue(errors.isEmpty(), "formReadable"))
                .observe(Level.INFO)
                .isNotValid();
    }

    /** The one 404: the same page and the same body for a missing entry and for another naturalist's. */
    private static String notFound(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        return "ecology/not-found";
    }

    private static void chrome(Model model, HttpServletRequest request) {
        Object param = request.getAttribute(CSRF_PARAM_ATTRIBUTE);
        Object token = request.getAttribute(CSRF_TOKEN_ATTRIBUTE);
        model.addAttribute("csrfParam", param instanceof String s ? s : "");
        model.addAttribute("csrfToken", token instanceof String s ? s : "");
    }

    private static ResponseEntity<List<JournalViews.ParticipantChoice>> json(List<JournalViews.ParticipantChoice> body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    /** Rebuilds a typed reference from a posted {@code domain|rank|name}; null when it names none. */
    private @Nullable EntityRef refOf(String encoded) {
        String[] parts = encoded.split("\\|", -1);
        if (parts.length != 3) {
            return null;
        }
        return codec.resolve(parts[0], parts[1], parts[2]);
    }

    /** The posted form of a reference, {@code domain|rank|name}; null when the codec cannot say its rank. */
    private @Nullable String encode(EntityRef ref) {
        try {
            return ref.domain().value() + JournalForms.SEPARATOR + codec.rankOf(ref) + JournalForms.SEPARATOR
                    + ref.displayLabel();
        } catch (InvariantViolationException unowned) {
            // no registered domain owns the reference (counted there): it shows by name, without a pattern link
            observer.noticeError("encode", "rankOf", unowned, Handling.SWALLOWED);
            return null;
        }
    }

    private @Nullable String patternHref(EntityRef ref) {
        String encoded = encode(ref);
        return encoded == null ? null : "/journal/patterns?subject=" + URLEncoder.encode(encoded, StandardCharsets.UTF_8);
    }

    private static String pretty(EntityRef ref) {
        return ref.displayLabel().replace('-', ' ');
    }

    private JournalViews.ParticipantLine participantLine(Participant participant) {
        return new JournalViews.ParticipantLine(pretty(participant.subject()),
                participant.count() == null ? "" : participant.count().toString(),
                participant.stage() == null ? "" : participant.stage(), patternHref(participant.subject()));
    }

    private static List<JournalViews.KindChoice> kinds() {
        return Arrays.stream(InteractionKind.values())
                .map(kind -> new JournalViews.KindChoice(kind.name(), kind.label()))
                .toList();
    }

    private static @Nullable InteractionKind kindOf(@Nullable String name) {
        return Arrays.stream(InteractionKind.values()).filter(kind -> kind.name().equals(name)).findFirst()
                .orElse(null);
    }

    private static String when(Instant instant) {
        return WHEN.format(instant.atZone(JournalSettings.GARDEN));
    }

    private static String day(@Nullable LocalDate date) {
        return date == null ? "" : DAY.format(date);
    }

    private static String minutes(Duration duration) {
        long minutes = duration.toMinutes();
        return minutes >= 60 && minutes % 60 == 0 ? (minutes / 60) + (minutes == 60 ? " hour" : " hours")
                : minutes + (minutes == 1 ? " minute" : " minutes");
    }

    /**
     * Where an entry happened, the zone by its name: one read of that zone. A zone the garden no longer lists, or a
     * failed read, is counted and shows as an unknown zone, so the entry page still shows.
     */
    private String namedPlace(MethodObserver methodObserver, NaturalistName viewer, @Nullable ZoneId zone,
                              @Nullable SubZoneName subZone) {
        if (zone == null) {
            return "";
        }
        String label = zoneNames(methodObserver, viewer, Set.of(zone)).getOrDefault(zone, UNKNOWN_ZONE);
        return place(label, subZone == null ? null : NamedValues.value(subZone));
    }

    /**
     * The names of the given zones, one read for the page. A failed read is counted and leaves the page without
     * names: each zone then shows as an unknown zone.
     */
    private Map<ZoneId, String> zoneNames(MethodObserver methodObserver, NaturalistName viewer, Set<ZoneId> zones) {
        if (zones.isEmpty()) {
            return Map.of();
        }
        try {
            List<ZoneInfo> found = zoneQuery.info().findByNameSet(zones).stream()
                    .filter(methodObserver.validState(Level.WARN, (i, info) -> i
                            .namedEntity(info, "zoneInfo")))
                    .toList();
            // a name is shown only for a zone the viewer can see
            Map<ZoneId, String> names = found.stream()
                    .filter(info -> info.visibleTo(viewer))
                    .collect(Collectors.toMap(ZoneInfo::id, info -> NamedValues.value(info.name())));
            // a zone the zone domain does not return shows as an unknown zone, a data defect counted at WARN; one it
            // returns that the viewer can no longer see (a share taken back) shows as one no longer shared, at INFO
            Set<ZoneId> returned = found.stream().map(ZoneInfo::id).collect(Collectors.toSet());
            Predicate<ZoneId> listed = methodObserver.validState(Level.WARN, (i, zone) -> i
                    .isTrue(returned.contains(zone), "zoneListed"));
            Predicate<ZoneId> shared = methodObserver.validState(Level.INFO, (i, zone) -> i
                    .isTrue(names.containsKey(zone), "zoneShared"));
            for (ZoneId zone : zones) {
                if (listed.test(zone)) {
                    shared.test(zone);
                }
            }
            Map<ZoneId, String> shown = new HashMap<>(names);
            found.stream()
                    .filter(info -> !names.containsKey(info.id()))
                    .forEach(info -> shown.put(info.id(), ZONE_NOT_SHARED));
            return shown;
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("zoneNameLookup", unavailable, Handling.SWALLOWED);
            return Map.of();
        }
    }

    private static String place(@Nullable String zone, @Nullable String subZone) {
        if (zone == null) {
            return "";
        }
        return subZone == null ? zone : zone + ", " + subZone;
    }

    /**
     * Why a retag was refused for dropping the organism a photo is submitted or shared for, naming it when {@code photo}
     * (the redirect's id) is one of this sighting's photos with such a share; else without the name. A missing or
     * unreadable id, and one that names none of this sighting's photos, are counted at INFO.
     */
    private static String shareKeptText(MethodObserver methodObserver, List<SightingPhoto> photos,
                                        @Nullable SightingPhotoId photo) {
        String unnamed = "This photo is shared for an organism it shows; it keeps that tag. " + USE_CORRECT;
        if (methodObserver.arguments(i -> i
                .entityId(photo, "photo"))
                .observe(Level.INFO)
                .isNotValid()) {
            return unnamed;
        }
        Optional<SightingPhoto> kept = photos.stream()
                .filter(shown -> photo.equals(shown.id()))
                .findFirst();
        if (methodObserver.state(s -> s
                .isPresent(kept, "photoOfSighting"))
                .observe(Level.INFO)
                .isNotValid()) {
            return unnamed;
        }
        PhotoShare share = kept.get().share();
        return share != null && share.holdsSubject()
                ? "This photo is " + shareWord(share) + " for " + pretty(share.subject()) + "; it keeps that tag. "
                + USE_CORRECT
                : unnamed;
    }

    private static String errorText(@Nullable String error, String skippedNote) {
        if (!skippedNote.isEmpty()) {
            return skippedNote;
        }
        return error == null ? "" : SIGHTING_ERRORS.get(error);
    }

    /**
     * The note for the photos skipped while recording, from the counts the redirect carried. The counts are the
     * caller's input: a pair that is not plain integers with {@code 0 < skipped <= sent} is counted at INFO and
     * shows no note. They stay strings so a tampered value is counted here instead of failing the page's binding.
     */
    private static String skippedNoteFor(MethodObserver methodObserver, @Nullable String skipped,
                                         @Nullable String sent) {
        boolean unreadable = methodObserver.arguments(i -> i
                .isTrue(skipped == null || isCount(skipped), "skippedNumber")
                .isTrue(sent == null || isCount(sent), "sentNumber"))
                .observe(Level.INFO)
                .isNotValid();
        if (unreadable || skipped == null) {
            return "";
        }
        int skippedCount = Integer.parseInt(skipped);
        @Nullable Integer sentCount = sent == null ? null : Integer.valueOf(sent);
        boolean outOfRange = methodObserver.arguments(i -> i
                .atLeast(skippedCount, 1, "skipped")
                .notNull(sentCount, "sent")
                .whenNotNull(sentCount, c -> c.atMost(skippedCount, sentCount, "skippedWithinSent")))
                .observe(Level.INFO)
                .isNotValid();
        return outOfRange ? "" : skippedCount + " of " + sentCount + " photos could not be added.";
    }

    /** Whether the text is a plain non-negative int: digits only, short enough to parse. */
    private static boolean isCount(String text) {
        if (text.isEmpty() || text.length() > 9) {
            return false;
        }
        for (int at = 0; at < text.length(); at++) {
            if (text.charAt(at) < '0' || text.charAt(at) > '9') {
                return false;
            }
        }
        return true;
    }

    // ---- rows ----------------------------------------------------------------------------------------------

    private JournalViews.Row row(JournalEntry entry, Map<ZoneId, String> zoneNames) {
        return switch (entry) {
            case JournalEntry.OfSighting of -> row(of.sighting(), zoneNames);
            case JournalEntry.OfStakeout of -> row(of.stakeout(), zoneNames);
            case JournalEntry.OfStory of -> row(of.story());
        };
    }

    /** An entry behind a pattern, as a link labelled like its row. */
    private JournalViews.Link link(JournalEntry entry, Map<ZoneId, String> zoneNames) {
        return switch (entry) {
            case JournalEntry.OfSighting of -> new JournalViews.Link(sightingTitle(of.sighting()),
                    "/journal/sightings/" + NamedValues.value(of.sighting().id()));
            case JournalEntry.OfStakeout of -> new JournalViews.Link(stakeoutTitle(of.stakeout(), zoneNames),
                    "/journal/stakeouts/" + NamedValues.value(of.stakeout().id()));
            case JournalEntry.OfStory of -> new JournalViews.Link(of.story().title(),
                    "/journal/stories/" + NamedValues.value(of.story().id()));
        };
    }

    private JournalViews.Row row(Sighting sighting, Map<ZoneId, String> zoneNames) {
        String detail = sighting.interactions().isEmpty() ? place(
                sighting.zone() == null ? null
                        : zoneNames.getOrDefault(sighting.zone(), UNKNOWN_ZONE),
                sighting.subZone() == null ? null : NamedValues.value(sighting.subZone()))
                : sighting.interactions().stream().map(this::sentence).findFirst().orElse("");
        return new JournalViews.Row("Sighting", when(sighting.observedOn()), sightingTitle(sighting), detail,
                "/journal/sightings/" + NamedValues.value(sighting.id()));
    }

    private JournalViews.Row row(Stakeout stakeout, Map<ZoneId, String> zoneNames) {
        // a spotted find has commas of its own, so a zone's finds are set apart with semicolons
        String between = stakeout.target() instanceof StakeoutTarget.OfZone ? "; " : ", ";
        String detail = stakeout.finds().stream()
                .map(find -> foundDetail(find.found()))
                .reduce((a, b) -> a + between + b).orElse("Nothing came.");
        return new JournalViews.Row("Stakeout", when(stakeout.startedOn()), stakeoutTitle(stakeout, zoneNames), detail,
                "/journal/stakeouts/" + NamedValues.value(stakeout.id()));
    }

    private JournalViews.Row row(Story story) {
        String body = story.body();
        return new JournalViews.Row("Story", DAY.format(story.writtenOn().atZone(JournalSettings.GARDEN)), story.title(),
                body.length() > 140 ? body.substring(0, 140) + "…" : body,
                "/journal/stories/" + NamedValues.value(story.id()));
    }

    private static String sightingTitle(Sighting sighting) {
        return sighting.participants().stream().map(each -> pretty(each.subject()))
                .reduce((a, b) -> a + ", " + b).orElse("A sighting") + " · " + when(sighting.observedOn());
    }

    /**
     * A stakeout's title. A watched zone is named as the journal names any zone, from the names read for the page:
     * its name only when the viewer can see it.
     */
    private static String stakeoutTitle(Stakeout stakeout, Map<ZoneId, String> zoneNames) {
        String watched = switch (stakeout.target()) {
            case StakeoutTarget.OfOrganism of -> pretty(of.participant().subject());
            case StakeoutTarget.OfZone zone -> zoneInTitle(zoneNames.get(stakeout.zone()));
        };
        return "Watched " + watched + " for " + minutes(stakeout.duration()) + " · " + when(stakeout.startedOn());
    }

    /**
     * A watched zone's name inside a title, where the labels for a zone that cannot be named read as part of the
     * sentence. {@code name} is what was read for the page, null when nothing was.
     */
    private static String zoneInTitle(@Nullable String name) {
        if (name == null || UNKNOWN_ZONE.equals(name)) {
            return "an unknown zone";
        }
        return ZONE_NOT_SHARED.equals(name) ? "a zone no longer shared with you" : name;
    }

    private String sentence(Interaction interaction) {
        return pretty(interaction.subject()) + " " + interaction.kind().label() + " " + pretty(interaction.object());
    }

    // ---- conditions ----------------------------------------------------------------------------------------

    /**
     * The conditions of one entry, looked up when it is read. A failed lookup is counted and the entry reads as
     * having none: the page still shows.
     */
    private JournalConditions conditionsOf(@Nullable Sighting sighting, @Nullable Stakeout stakeout) {
        try {
            return conditionQuery.forEntries(sighting == null ? List.of() : List.of(sighting),
                    stakeout == null ? List.of() : List.of(stakeout));
        } catch (RuntimeException unavailable) {
            // a read page never throws: the entry reads without conditions
            observer.noticeError("conditionsOf", "conditionLookup", unavailable, Handling.SWALLOWED);
            return new JournalConditions(Map.of(), Map.of());
        }
    }

    /** The conditions box of a page; an invalid soil reading is counted and the box reads without it. */
    private static JournalViews.ConditionsBox conditionsBox(MethodObserver methodObserver, Conditions conditions) {
        String soil = conditions.soilProfile() == null ? null : NamedValues.value(conditions.soilProfile());
        Conditions.SoilReading reading = conditions.soilTemperature();
        if (reading == null || methodObserver.state(s -> s.valueObjectOrNull(reading, "soilTemperature"))
                .observe(Level.WARN).isNotValid()) {
            return new JournalViews.ConditionsBox(soil, null, null, null);
        }
        String depth = NamedValues.value(reading.depth()).stripTrailingZeros().toPlainString();
        return new JournalViews.ConditionsBox(soil, "soil temperature at " + depth + " in",
                reading.celsius().withUnit(),
                "read by " + NamedValues.value(reading.sensor()) + " at " + when(reading.recordedAt()));
    }

    // ---- photos --------------------------------------------------------------------------------------------

    private JournalViews.PhotoTile photoTile(SightingId sighting, SightingPhoto photo, List<Participant> participants) {
        String base = "/journal/sightings/" + NamedValues.value(sighting) + "/photos/" + NamedValues.value(photo.id());
        // the photo itself is served by the photos domain, to its owner alone
        String stored = "/photos/" + NamedValues.value(photo.photo());
        List<JournalViews.TagChoice> tags = new ArrayList<>();
        for (Participant participant : participants) {
            String encoded = encode(participant.subject());
            if (encoded != null) {
                tags.add(new JournalViews.TagChoice(encoded, pretty(participant.subject()),
                        photo.shows().contains(participant.subject())));
            }
        }
        PhotoShare share = photo.share();
        List<JournalViews.ShareChoice> shareChoices = new ArrayList<>();
        if (share == null || share.status() == ShareStatus.RETURNED) {
            // a private or returned photo may be shared for any organism it shows
            for (EntityRef shown : photo.shows()) {
                String encoded = encode(shown);
                if (encoded != null) {
                    shareChoices.add(new JournalViews.ShareChoice(encoded, pretty(shown)));
                }
            }
        }
        return new JournalViews.PhotoTile(stored, stored + "/tile", base + "/delete", base + "/tags", tags,
                "/journal/photos/" + NamedValues.value(photo.id()) + "/share", shareStatus(share), shareChoices);
    }

    /** Where a photo's share stands, in the words the page shows; empty while the photo is private. */
    private static String shareStatus(@Nullable PhotoShare share) {
        if (share == null) {
            return "";
        }
        return switch (share.status()) {
            case SUBMITTED -> "Submitted for review · " + pretty(share.subject());
            case SHARED -> "Shared · " + pretty(share.subject());
            case RETURNED -> "Returned: " + share.note();
        };
    }

    /** "submitted" or "shared": how the refusal to drop a share's organism names the share. */
    private static String shareWord(PhotoShare share) {
        return share.status() == ShareStatus.SHARED ? "shared" : "submitted";
    }

    /** The ancestors a participant may be corrected to, nearest first, each named with its rank. */
    private List<JournalViews.CorrectChoice> correctChoices(List<EntityRef> ancestors) {
        List<JournalViews.CorrectChoice> choices = new ArrayList<>();
        for (EntityRef ancestor : ancestors) {
            String encoded = encode(ancestor);
            if (encoded != null) {
                String rank = encoded.split("\\|", -1)[1].toLowerCase(Locale.ENGLISH);
                choices.add(new JournalViews.CorrectChoice(encoded, pretty(ancestor) + " (" + rank + ")"));
            }
        }
        return choices;
    }

    /** The tiles of the photos that show the participant; {@code tiles} is {@code photos} in the same order. */
    private static List<JournalViews.PhotoTile> photosShowing(Participant participant, List<SightingPhoto> photos,
                                                              List<JournalViews.PhotoTile> tiles) {
        List<JournalViews.PhotoTile> showing = new ArrayList<>();
        for (int at = 0; at < photos.size(); at++) {
            if (photos.get(at).shows().contains(participant.subject())) {
                showing.add(tiles.get(at));
            }
        }
        return showing;
    }

    private String photoRefused(SightingId id, HttpServletResponse response, Model model,
                                HttpServletRequest request) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        model.addAttribute("back", "/journal/sightings/" + NamedValues.value(id));
        chrome(model, request);
        return "ecology/photo-refused";
    }

    // ---- forms, shown again --------------------------------------------------------------------------------

    private String sightingFormAgain(JournalForms.SightingForm form, List<String> errors, String action,
                                     String heading, String cancel, boolean photos, HttpServletRequest request,
                                     HttpServletResponse response, Model model, @Nullable ZoneId storedZone,
                                     NaturalistName viewer, boolean canIdentify, boolean searchAgain) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        List<String> refs = rows(form.participantRef());
        List<String> counts = rows(form.participantCount());
        List<String> stages = rows(form.participantStage());
        List<String> modes = rows(form.participantMode());
        List<JournalViews.ParticipantRow> participants = new ArrayList<>();
        for (int row = 0; row < Math.max(refs.size(), modes.size()); row++) {
            String ref = at(refs, row);
            if (JournalForms.identifying(modes, row)) {
                // the identify row has no organism yet: it comes back as it was, or on Search once its answer is spent
                participants.add(new JournalViews.ParticipantRow("", "", at(counts, row), at(stages, row),
                        searchAgain ? JournalViews.ParticipantRow.SEARCH : JournalViews.ParticipantRow.IDENTIFY));
            } else if (!ref.isBlank()) {
                participants.add(new JournalViews.ParticipantRow(ref, JournalForms.labelOf(ref).replace('-', ' '),
                        at(counts, row), at(stages, row)));
            }
        }
        List<String> shown = errors;
        if (canIdentify && !searchAgain && form.identifies() && !errors.contains(NO_IDENTIFY_PHOTO)) {
            // a file input cannot be filled in again
            shown = new ArrayList<>(errors);
            shown.add("Choose the photo to identify again.");
        }
        List<String> subjects = rows(form.interactionSubject());
        List<String> kinds = rows(form.interactionKind());
        List<String> objects = rows(form.interactionObject());
        List<JournalViews.InteractionRow> interactions = new ArrayList<>();
        for (int row = 0; row < subjects.size(); row++) {
            interactions.add(new JournalViews.InteractionRow(subjects.get(row), at(kinds, row), at(objects, row)));
        }
        model.addAttribute("form", new JournalViews.SightingForm(action, heading, cancel,
                JournalForms.text(form.observedOn()), participants, interactions,
                places(viewer, JournalForms.text(form.zone()),
                        JournalForms.text(form.subZone()), storedZone, photos),
                JournalForms.text(form.notes()), kinds(), List.copyOf(shown), photos, canIdentify,
                form.target()));
        chrome(model, request);
        return "ecology/sightingForm";
    }

    private String stakeoutFormAgain(JournalForms.StakeoutForm form, List<String> errors, String action,
                                     String heading, String cancel, HttpServletRequest request,
                                     HttpServletResponse response, Model model, @Nullable ZoneId storedZone,
                                     NaturalistName viewer) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        String target = JournalForms.text(form.targetRef());
        List<String> refs = rows(form.foundRef());
        List<String> kinds = rows(form.foundKind());
        List<String> counts = rows(form.foundCount());
        List<JournalViews.FoundRow> found = new ArrayList<>();
        for (int row = 0; row < refs.size(); row++) {
            if (!refs.get(row).isBlank()) {
                found.add(new JournalViews.FoundRow(refs.get(row), JournalForms.labelOf(refs.get(row)).replace('-', ' '),
                        at(kinds, row), at(counts, row)));
            }
        }
        model.addAttribute("form", new JournalViews.StakeoutForm(action, heading, cancel, JournalForms.text(form.startedOn()),
                JournalForms.text(form.minutes()),
                new JournalViews.ParticipantRow(target, JournalForms.labelOf(target).replace('-', ' '), "", ""), found,
                places(viewer, JournalForms.text(form.zone()),
                        JournalForms.text(form.subZone()), storedZone, NEW_STAKEOUT.equals(action)),
                JournalForms.text(form.notes()), kinds(), errors));
        chrome(model, request);
        return "ecology/stakeoutForm";
    }

    private String zoneStakeoutFormAgain(ZoneStakeoutForm form, List<String> errors, String action, String heading,
                                         String cancel, HttpServletRequest request, HttpServletResponse response,
                                         Model model, @Nullable ZoneId storedZone, NaturalistName viewer) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        List<JournalViews.SpottedRow> spotted = form.rows().stream()
                .map(row -> new JournalViews.SpottedRow(row.words(), row.ref(),
                        row.ref().isBlank() ? row.typed() : pretty(JournalForms.labelOf(row.ref())), row.where(),
                        row.count()))
                .toList();
        model.addAttribute("form", new JournalViews.ZoneStakeoutView(action, heading, cancel, form.startedOn(),
                form.minutes(), atLeastOneRow(spotted),
                places(viewer, form.zone(), form.subZone(), storedZone, NEW_ZONE_STAKEOUT.equals(action)),
                form.notes(), wheres(), errors));
        chrome(model, request);
        return "ecology/zoneStakeoutForm";
    }

    private String storyFormAgain(NaturalistName me, JournalForms.StoryForm form, List<String> errors,
                                  String action, String heading, String cancel, HttpServletRequest request,
                                  HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        model.addAttribute("form", storyForm(me, action, heading, cancel, JournalForms.text(form.title()),
                JournalForms.text(form.body()), form.readableSightingIds(), form.readableStakeoutIds(),
                errors));
        chrome(model, request);
        return "ecology/storyForm";
    }

    /**
     * The story form with the naturalist's recent entries to link, and every entry already linked even when it
     * is older than the page, labelled like the rest (read by id, one select each), so saving never drops a link
     * the naturalist did not remove.
     */
    private JournalViews.StoryForm storyForm(NaturalistName me, String action, String heading, String cancel,
                                             String title, String body, Set<SightingId> linkedSightings,
                                             Set<StakeoutId> linkedStakeouts, List<String> errors) {
        MethodObserver methodObserver = observer.forMethod("storyForm");
        Map<SightingId, Sighting> sightings = new LinkedHashMap<>();
        journalQuery.sightings().forNaturalist(me, PageRequest.console(0)).content().stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> sightings.put(each.id(), each));
        journalQuery.sightings().forNaturalistAndIds(me, linkedSightings).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> sightings.putIfAbsent(each.id(), each));
        List<JournalViews.LinkChoice> sightingChoices = sightings.values().stream()
                .map(each -> new JournalViews.LinkChoice(NamedValues.value(each.id()).toString(), sightingTitle(each),
                        linkedSightings.contains(each.id())))
                .toList();
        Map<StakeoutId, Stakeout> stakeouts = new LinkedHashMap<>();
        journalQuery.stakeouts().forNaturalist(me, PageRequest.console(0)).content().stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.aggregate(e, "stakeout")))
                .forEach(each -> stakeouts.put(each.id(), each));
        // only the linked stakeouts the first page left out: each read assembles its stakeouts' finds, so a linked
        // stakeout already on the page is not read (and its finds not assembled) a second time
        Set<StakeoutId> offThePage = new HashSet<>(linkedStakeouts);
        offThePage.removeAll(stakeouts.keySet());
        if (!offThePage.isEmpty()) {
            journalQuery.stakeouts().forNaturalistAndIds(me, offThePage).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, e) -> s.aggregate(e, "stakeout")))
                    .forEach(each -> stakeouts.putIfAbsent(each.id(), each));
        }
        Map<ZoneId, String> names = zoneNames(methodObserver, me, watchedZones(stakeouts.values().stream()));
        List<JournalViews.LinkChoice> stakeoutChoices = stakeouts.values().stream()
                .map(each -> new JournalViews.LinkChoice(NamedValues.value(each.id()).toString(),
                        stakeoutTitle(each, names),
                        linkedStakeouts.contains(each.id())))
                .toList();
        return new JournalViews.StoryForm(action, heading, cancel, title, body, sightingChoices, stakeoutChoices, errors);
    }

    /**
     * The garden's zones and sub-zones for the form's two selects, read in one select each, with the chosen values
     * kept even when the garden no longer lists them. A failed read is counted and leaves the garden without
     * zones: the form still shows, and says so. {@code newEntry} offers the way to add a zone, which only a new
     * entry's form does: it leads to a new form, so it would drop an edit.
     */
    private JournalViews.PlaceChoices places(NaturalistName viewer, String zone, String subZone,
                                             @Nullable ZoneId storedZone, boolean newEntry) {
        MethodObserver methodObserver = observer.forMethod("places");
        List<ZoneInfo> zones;
        List<SubZone> subZones;
        boolean unreadable = false;
        try {
            zones = zoneQuery.info().visibleTo(viewer).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "zone")))
                    .toList();
            Set<ZoneId> ids = new HashSet<>();
            zones.forEach(each -> ids.add(each.id()));
            subZones = ids.isEmpty() ? List.of() : zoneQuery.subZones().forZones(ids).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "subZone")))
                    .toList();
        } catch (RuntimeException unavailable) {
            // a form never throws on a failed read: it shows without zones
            methodObserver.noticeError("zoneLookup", unavailable, Handling.SWALLOWED);
            zones = List.of();
            subZones = List.of();
            unreadable = true;
        }
        Map<ZoneId, String> names = new HashMap<>();
        zones.forEach(each -> names.put(each.id(), NamedValues.value(each.name())));
        List<JournalViews.Choice> zoneChoices = new ArrayList<>(zones.stream()
                .map(each -> new JournalViews.Choice(zoneText(each.id()), NamedValues.value(each.name())))
                .sorted(Comparator.comparing(JournalViews.Choice::label))
                .toList());
        List<JournalViews.SubZoneChoice> subZoneChoices = new ArrayList<>(subZones.stream()
                .map(each -> new JournalViews.SubZoneChoice(NamedValues.value(each.name()),
                        pretty(NamedValues.value(each.name())), names.getOrDefault(each.parentZone(), UNKNOWN_ZONE)))
                .sorted(Comparator.comparing(JournalViews.SubZoneChoice::zone)
                        .thenComparing(JournalViews.SubZoneChoice::label))
                .toList());
        boolean zoneNotShared = false;
        if (!zone.isEmpty() && zoneChoices.stream().noneMatch(each -> each.value().equals(zone))) {
            zoneNotShared = storedZone != null && zone.equals(zoneText(storedZone))
                    && zoneExists(methodObserver, storedZone);
            zoneChoices.add(new JournalViews.Choice(zone, zoneNotShared ? ZONE_NOT_SHARED
                    : UNKNOWN_ZONE + " (not in your garden)"));
        }
        if (!subZone.isEmpty() && subZoneChoices.stream().noneMatch(each -> each.value().equals(subZone))) {
            // a sub-zone of a zone no longer shared is worded as its zone is
            String why = zoneNotShared ? SUB_ZONE_NOT_SHARED : " (not in your garden)";
            subZoneChoices.add(new JournalViews.SubZoneChoice(subZone, pretty(subZone) + why, ""));
        }
        return new JournalViews.PlaceChoices(!zoneChoices.isEmpty(), zone, subZone, zoneChoices, subZoneChoices,
                newEntry, unreadable);
    }

    /** The zone the naturalist's own stakeout stores, for the form shown again after a refusal; none when unreadable. */
    private @Nullable ZoneId storedStakeoutZone(NaturalistName viewer, StakeoutId id) {
        return journalQuery.stakeouts().forNaturalistAndId(viewer, id).map(Stakeout::zone).orElse(null);
    }

    /**
     * Whether the entry's own stored zone still exists, which the form asks only when the viewer cannot see it: a
     * missing zone and one no longer shared are worded differently on the edit form, never on a posted value.
     */
    private boolean zoneExists(MethodObserver methodObserver, ZoneId zone) {
        return zoneInfo(methodObserver, zone).isPresent();
    }

    /** One zone's info; a failed read is counted and answers as a missing zone, so a form still shows. */
    private Optional<ZoneInfo> zoneInfo(MethodObserver methodObserver, ZoneId zone) {
        try {
            return zoneQuery.info().getByName(zone);
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("zoneLookup", unavailable, Handling.SWALLOWED);
            return Optional.empty();
        }
    }

    /**
     * The zone a new form opens on, from {@code ?zone=}: only a zone the viewer can see. An absent, unreadable,
     * unknown or invisible value is ignored without a word on the form, counted at INFO.
     */
    private String preselected(MethodObserver methodObserver, NaturalistName viewer, @Nullable String zone) {
        if (zone == null || zone.isBlank()) {
            return "";
        }
        ZoneId parsed = JournalForms.zoneId(zone).orElse(null);
        if (methodObserver.arguments(i -> i
                .entityId(parsed, "zone"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "";
        }
        // a stored zone that is not well formed is counted at WARN and treated as not visible
        boolean visible = zoneInfo(methodObserver, parsed)
                .filter(methodObserver.validState(Level.WARN, (s, info) -> s.namedEntity(info, "zoneInfo")))
                .filter(info -> info.visibleTo(viewer))
                .isPresent();
        methodObserver.state(i -> i.isTrue(visible, "zoneParamVisible")).observe(Level.INFO);
        return visible ? zoneText(parsed) : "";
    }

    /** A zone as a form value: its id's text, or empty for none. */
    private static String zoneText(@Nullable ZoneId zone) {
        return zone == null ? "" : NamedValues.value(zone).toString();
    }

    private static String pretty(String slug) {
        return slug.replace('-', ' ');
    }

    /** A repeated field as posted, one entry per row; one that was not posted has no rows. */
    private static List<String> rows(@Nullable List<String> posted) {
        return posted == null ? List.of() : posted;
    }

    private static String at(List<String> values, int row) {
        return row < values.size() ? values.get(row) : "";
    }

    // ---- patterns, worded ----------------------------------------------------------------------------------

    private static List<JournalViews.GroupLine> groupLines(List<Pattern.Group> groups,
                                                           Map<SightingId, Sighting> sightings) {
        return groups.stream()
                .map(group -> new JournalViews.GroupLine(group.label(), group.count(), group.entries().stream()
                        .filter(sightings::containsKey)
                        .map(each -> new JournalViews.Link(sightingTitle(sightings.get(each)),
                                "/journal/sightings/" + NamedValues.value(each)))
                        .toList()))
                .toList();
    }

    private static List<JournalViews.RateLine> rateLines(List<Pattern.RateGroup> rates,
                                                         Map<StakeoutId, Stakeout> stakeouts,
                                                         Map<ZoneId, String> zoneNames) {
        return rates.stream()
                .map(rate -> new JournalViews.RateLine(rate.label(), rate.perTenMinutes().toPlainString(),
                        minutes(rate.watched()), rate.entries().stream()
                                .filter(stakeouts::containsKey)
                                .map(each -> new JournalViews.Link(stakeoutTitle(stakeouts.get(each), zoneNames),
                                        "/journal/stakeouts/" + NamedValues.value(each)))
                                .toList()))
                .toList();
    }
}
