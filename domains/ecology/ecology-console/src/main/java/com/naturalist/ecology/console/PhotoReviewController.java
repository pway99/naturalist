package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.PhotoShare;
import com.naturalist.ecology.journal.PhotoReview;
import com.naturalist.ecology.journal.PhotoReviewCommand;
import com.naturalist.ecology.journal.PhotoReviewQuery;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.resilience.BulkheadFullException;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The review queue at {@code /admin/photo-reviews}: the journal photos naturalists submitted for sharing, oldest first,
 * each with the organism it is for, who submitted it, the model's identification when there is one and links to search
 * the name elsewhere, and a form to approve it or return it with a note. Only the admin reaches it: the app's security
 * admits {@code /admin/**} to the admin role alone, so this console, which has no security of its own, checks nothing.
 *
 * <p>A submitted photo is still private, and {@code /photos/{id}} serves a private photo to its owner alone. The admin
 * sees it through {@code /admin/photo-reviews/{id}/image}, which serves a photo only while it waits for review, and
 * never makes it public: the bytes are read from the photo store through photos-api, uncached.
 */
@Controller
public class PhotoReviewController {

    private static final Observer observer = Observer.forClass(PhotoReviewController.class);

    private static final String QUEUE = "/admin/photo-reviews";
    private static final String REDIRECT_TO_QUEUE = "redirect:" + QUEUE;
    private static final String NOTICE = "notice";
    private static final String NOT_WAITING = "That photo is no longer waiting for review.";
    private static final String CSRF_PARAM_ATTRIBUTE = "naturalistCsrfParam";
    private static final String CSRF_TOKEN_ATTRIBUTE = "naturalistCsrfToken";
    /** The domains whose names BugGuide (insects and spiders of North America) can be searched for. */
    private static final Set<String> BUGGUIDE_DOMAINS = Set.of("insects", "arachnids");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);

    private final PhotoReviewQuery reviewQuery;
    private final PhotoReviewCommand reviewCommand;
    private final PhotoQuery photoQuery;
    private final ImageStore imageStore;

    public PhotoReviewController(PhotoReviewQuery reviewQuery, PhotoReviewCommand reviewCommand, PhotoQuery photoQuery,
                                 ImageStore imageStore) {
        this.reviewQuery = Objects.requireNonNull(reviewQuery, "reviewQuery");
        this.reviewCommand = Objects.requireNonNull(reviewCommand, "reviewCommand");
        this.photoQuery = Objects.requireNonNull(photoQuery, "photoQuery");
        this.imageStore = Objects.requireNonNull(imageStore, "imageStore");
    }

    @GetMapping(QUEUE)
    String photoReviews(@RequestParam(value = "page", defaultValue = "0") Integer page, HttpServletRequest request,
                        Model model) {
        MethodObserver methodObserver = observer.forMethod("photoReviews");
        // a page number from the URL that cannot be one shows the first page, counted
        boolean readable = !methodObserver.arguments(i -> i.atLeast(page, 0, "page")).observe(Level.INFO).isNotValid();
        Page<PhotoReview> reviews = reviewQuery.pending(PageRequest.console(readable ? page : 0));
        // a stored review that fails its rules is left out of the queue, counted
        List<JournalViews.ReviewRow> rows = reviews.content().stream()
                .filter(methodObserver.validState(Level.WARN, (s, review) -> s.readModel(review, "review")))
                .map(PhotoReviewController::row)
                .toList();
        model.addAttribute("rows", rows);
        model.addAttribute("page", reviews);
        if (!model.containsAttribute(NOTICE)) {
            model.addAttribute(NOTICE, "");
        }
        Object param = request.getAttribute(CSRF_PARAM_ATTRIBUTE);
        Object token = request.getAttribute(CSRF_TOKEN_ATTRIBUTE);
        model.addAttribute("csrfParam", param instanceof String s ? s : "");
        model.addAttribute("csrfToken", token instanceof String s ? s : "");
        return "ecology/photoReviews";
    }

    @PostMapping(QUEUE + "/{id}/approve")
    String approve(@PathVariable(required = false) SightingPhotoId id, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("approve");
        if (unreadable(methodObserver, id)) {
            redirect.addFlashAttribute(NOTICE, NOT_WAITING);
            return REDIRECT_TO_QUEUE;
        }
        PhotoReview approved;
        try {
            approved = reviewCommand.approve(id);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown: decided or deleted since the page was drawn, or refused by the organism's
            // domain; nothing was shared
            redirect.addFlashAttribute(NOTICE, "That photo could not be shared: it is no longer waiting for review,"
                    + " or its organism's page refused it.");
            return REDIRECT_TO_QUEUE;
        }
        if (methodObserver.state(s -> s.readModel(approved, "approved")).observe(Level.WARN).isNotValid()) {
            // shared, but the answer fails its rules: the notice does not name the organism
            redirect.addFlashAttribute(NOTICE, "Shared on its organism's page.");
            return REDIRECT_TO_QUEUE;
        }
        redirect.addFlashAttribute(NOTICE, "Shared on the page of " + pretty(approved.subject()) + ".");
        return REDIRECT_TO_QUEUE;
    }

    @PostMapping(QUEUE + "/{id}/return")
    String returnWithNote(@PathVariable(required = false) SightingPhotoId id,
                          @RequestParam(value = "note", required = false) @Nullable String note,
                          RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("returnWithNote");
        if (unreadable(methodObserver, id)) {
            redirect.addFlashAttribute(NOTICE, NOT_WAITING);
            return REDIRECT_TO_QUEUE;
        }
        if (methodObserver.arguments(i -> i
                .notBlank(note, "note")
                .maxLength(note, PhotoShare.MAX_NOTE_LENGTH, "note"))
                .observe(Level.INFO)
                .isNotValid()) {
            redirect.addFlashAttribute(NOTICE, note == null || note.isBlank()
                    ? "A returned photo needs a note for the naturalist."
                    : "A note can be at most " + PhotoShare.MAX_NOTE_LENGTH + " characters.");
            return REDIRECT_TO_QUEUE;
        }
        PhotoReview returned;
        try {
            returned = reviewCommand.returnWithNote(id, note);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown: decided or deleted since the page was drawn
            redirect.addFlashAttribute(NOTICE, "That photo could not be returned: it is no longer waiting for review.");
            return REDIRECT_TO_QUEUE;
        }
        if (methodObserver.state(s -> s.readModel(returned, "returned")).observe(Level.WARN).isNotValid()) {
            // returned, but the answer fails its rules: the notice does not name the naturalist
            redirect.addFlashAttribute(NOTICE, "Returned to its naturalist with your note.");
            return REDIRECT_TO_QUEUE;
        }
        redirect.addFlashAttribute(NOTICE, "Returned to " + NamedValues.value(returned.naturalist()) + " with your note.");
        return REDIRECT_TO_QUEUE;
    }

    /**
     * Streams a photo that waits for review to the reviewer, never cached anywhere. A malformed id, a photo that is not
     * waiting, a missing photo row and a missing file are the same uncached 404; a full read cap is a 503.
     */
    @GetMapping(QUEUE + "/{id}/image")
    ResponseEntity<Resource> image(@PathVariable(required = false) SightingPhotoId id) {
        MethodObserver methodObserver = observer.forMethod("image");
        Optional<PhotoReview> waiting = waiting(methodObserver, id);
        if (waiting.isEmpty()) {
            return notFound();
        }
        Optional<Photo> photo = photoQuery.byId(waiting.get().photo())
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "photo")));
        if (methodObserver.state(s -> s.isPresent(photo, "photoFound")).observe(Level.WARN).isNotValid()) {
            return notFound();
        }
        Optional<StoredImage> found;
        try {
            found = imageStore.read(PhotoSettings.IMAGE_SPACE, photo.get().file(), ImageVariant.PHOTO);
        } catch (BulkheadFullException busy) {
            // the store's read cap is full: the browser retries this one photo
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "1")
                    .cacheControl(CacheControl.noStore())
                    .build();
        }
        if (methodObserver.state(s -> s.isPresent(found, "fileFound")).observe(Level.WARN).isNotValid()) {
            return notFound();
        }
        StoredImage stored = found.get();
        if (methodObserver.state(s -> s.valueObject(stored, "stored")).observe(Level.WARN).isNotValid()) {
            return notFound();
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(stored.mediaType());
        } catch (InvalidMediaTypeException unparsable) {
            methodObserver.noticeError("mediaTypeParse", unparsable, Handling.SWALLOWED);
            return notFound();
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

    /**
     * The photo while it waits for review; empty, counted at INFO, for a malformed id or one that is not waiting, and
     * at WARN for a review that fails its rules.
     */
    private Optional<PhotoReview> waiting(MethodObserver methodObserver, @Nullable SightingPhotoId id) {
        if (unreadable(methodObserver, id)) {
            return Optional.empty();
        }
        Optional<PhotoReview> waiting = reviewQuery.pending(id);
        methodObserver.state(s -> s.isPresent(waiting, "waitingForReview")).observe(Level.INFO);
        // a review that fails its rules is answered as not waiting, counted
        return waiting.filter(methodObserver.validState(Level.WARN, (s, review) -> s.readModel(review, "review")));
    }

    /** Whether an id from the URL cannot be one: counted at INFO, and the caller answers as for a photo not waiting. */
    private static boolean unreadable(MethodObserver methodObserver, @Nullable SightingPhotoId id) {
        return methodObserver.arguments(i -> i.entityId(id, "id")).observe(Level.INFO).isNotValid();
    }

    private static JournalViews.ReviewRow row(PhotoReview review) {
        Identification identification = review.identification();
        String confidence = identification == null ? ""
                : Math.round(identification.confidence() * 100) + "%";
        String evidence = identification == null ? "" : identification.evidence();
        return new JournalViews.ReviewRow(NamedValues.value(review.id()).toString(), pretty(review.subject()),
                NamedValues.value(review.naturalist()), WHEN.format(review.submittedOn().atZone(JournalSettings.GARDEN)),
                confidence, evidence, searches(review.subject()));
    }

    /** Where the reviewer checks the name: EOL and iNaturalist always, BugGuide for insects and arachnids. */
    private static List<JournalViews.Link> searches(EntityRef subject) {
        String name = URLEncoder.encode(pretty(subject), StandardCharsets.UTF_8);
        List<JournalViews.Link> links = new ArrayList<>();
        links.add(new JournalViews.Link("EOL", "https://eol.org/search?q=" + name));
        links.add(new JournalViews.Link("iNaturalist", "https://www.inaturalist.org/search?q=" + name));
        if (BUGGUIDE_DOMAINS.contains(subject.domain().value())) {
            links.add(new JournalViews.Link("BugGuide", "https://bugguide.net/index.php?q=search&keys=" + name));
        }
        return List.copyOf(links);
    }

    private static String pretty(EntityRef ref) {
        return ref.displayLabel().replace('-', ' ');
    }

    /** An uncached 404: the same answer for every photo the reviewer may not see here. */
    private static ResponseEntity<Resource> notFound() {
        return ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build();
    }
}
