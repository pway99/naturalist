package com.naturalist.identification.console;

import com.naturalist.ecology.journal.TooManyPendingIdentificationsException;
import com.naturalist.ecology.journal.IdentifyRow;
import com.naturalist.ecology.journal.JournalCommand;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.resilience.BulkheadFullException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/**
 * The shared identify page: a photo and what to identify in it go to the naturalist's journal as an identification
 * request, which is identified later, off the request; the naturalist lands on the journal, told it was submitted.
 * Nothing reaches a public page from here.
 */
@Controller
@RequestMapping("/identify")
public class IdentificationController {

    private static final Observer observer = Observer.forClass(IdentificationController.class);

    // Written by the app's NaturalistHeaderInterceptor (same literal, by convention).
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    private static final String FORM = "identification/identify";

    /**
     * The {@code limit} values this page has copy for: the ones the app's rate filter ({@code RATE}) and
     * {@link #identify} ({@code WAITING}, {@code BUSY}) redirect with. A budget refusal no longer reaches this page:
     * the worker settles the request with it.
     */
    private static final Set<String> KNOWN_LIMITS = Set.of("RATE", "WAITING", "BUSY");

    /** The {@code limit} value for a naturalist who already has as many identifications waiting as they may. */
    private static final String WAITING_LIMIT = "WAITING";

    /** The {@code limit} value for a photo the store could not take now: its write cap is full or it timed out. */
    private static final String BUSY_LIMIT = "BUSY";

    /** Flash attribute: true when an identification was just submitted, for {@code /journal} to say so. */
    static final String SUBMITTED_ATTRIBUTE = "submitted";

    /** The {@code error} values {@link #identify} redirects with. */
    private static final Set<String> KNOWN_ERRORS = Set.of("target", "location", "notes", "area", "image");

    private final JournalCommand journalCommand;
    private final ImageStore imageStore;

    public IdentificationController(JournalCommand journalCommand, ImageStore imageStore) {
        this.journalCommand = journalCommand;
        this.imageStore = imageStore;
    }

    private static Optional<NaturalistName> currentNaturalist(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank() ? Optional.of(NaturalistName.of(s)) : Optional.empty();
    }

    @GetMapping
    String identifyForm(@RequestParam(name = "limit", required = false) String limit,
                        @RequestParam(name = "error", required = false) String error,
                        Model model) {
        MethodObserver methodObserver = observer.forMethod("identifyForm");
        // an unknown value is a hand-edited or stale link: counted, and left out so the page shows no message for it
        if (limit != null && !methodObserver.arguments(i -> i
                .isTrue(KNOWN_LIMITS.contains(limit), "limit"))
                .observe(Level.INFO)
                .isNotValid()) {
            model.addAttribute("limit", limit);
        }
        if (error != null && !methodObserver.arguments(i -> i
                .isTrue(KNOWN_ERRORS.contains(error), "error"))
                .observe(Level.INFO)
                .isNotValid()) {
            model.addAttribute("error", error);
        }
        return FORM;
    }

    @PostMapping
    String identify(@RequestParam("image") MultipartFile imageFile,
                    @RequestParam(name = "target", required = false) String target,
                    @RequestParam(name = "location", required = false) String location,
                    @RequestParam(name = "capturedAt", required = false) String capturedAt,
                    @RequestParam(name = "notes", required = false) String notes,
                    @RequestParam(name = "areaLat", required = false) String areaLat,
                    @RequestParam(name = "areaLon", required = false) String areaLon,
                    HttpServletRequest request, HttpServletResponse response, Model model,
                    RedirectAttributes redirectAttributes) {
        MethodObserver methodObserver = observer.forMethod("identify");
        Optional<NaturalistName> me = currentNaturalist(request);
        if (methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/identify";
        }
        // the signed-in name is our own code's value: one that breaks its rules is a fault, and nothing is recorded for it
        NaturalistName naturalist = me.get();
        methodObserver.state(i -> i
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        // the words are checked here, before anything is read or spent, so a blank or over-long target costs nothing
        if (methodObserver.arguments(i -> i
                .notBlank(target, "target")
                .whenNotNull(target, c -> c
                        .maxLength(target.strip(), IdentifyRow.MAX_TARGET_LENGTH, "target")))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/identify?error=target";
        }
        if (methodObserver.arguments(i -> i
                .whenNotNull(location, c -> c
                        .maxLength(location.strip(), IdentifyRow.MAX_LOCATION_LENGTH, "location")))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/identify?error=location";
        }
        if (methodObserver.arguments(i -> i
                .maxLength(notes, Sighting.MAX_NOTES_LENGTH, "notes"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/identify?error=notes";
        }

        // the sighting is observed when the photo was taken, else now
        Instant observedOn = Instant.now();
        if (StringUtils.isNotBlank(capturedAt)) {
            try {
                observedOn = Instant.parse(capturedAt);
            } catch (DateTimeParseException unparsable) {
                // an unreadable capture time is caller input we carry on without: counted, observed now
                methodObserver.refused("capturedAt").observe(Level.INFO);
            }
        }

        // the claimed cell is the model's hint and, resolved against the photo's location, the sighting's area; the
        // naturalist's words for where are context for the model only, never stored
        GridCell area = GridCell.of(areaLat, areaLon);
        if (methodObserver.arguments(i -> i
                .valueObjectOrNull(area, "area"))
                .observe(Level.INFO)
                .isNotValid()) {
            // A claimed cell that is unreadable or off the lattice -- the image is not read, nothing is stored.
            return "redirect:/identify?error=area";
        }

        byte[] bytes;
        try {
            bytes = imageFile.getBytes();
        } catch (IOException unreadable) {
            // the multipart body could not be read -- nothing is stored, the naturalist tries again
            methodObserver.noticeError("multipartRead", unreadable, Handling.SWALLOWED);
            return "redirect:/identify?error=image";
        }
        ImageUpload upload = ImageUpload.of(bytes);
        if (methodObserver.arguments(i -> i
                .valueObject(upload, "imageFile"))
                .observe(Level.INFO)
                .isNotValid()) {
            // The upload is not a JPEG/PNG/WebP (or is oversize) -- nothing is stored.
            return imageRefused(response, model);
        }

        try {
            imageStore.requireStorable(upload);
        } catch (InvariantViolationException unstorable) {
            // A valid JPEG/PNG/WebP the store cannot use (undecodable, or a declared pixel bomb) -- nothing is stored.
            methodObserver.refused("uploadStorable").observe(Level.INFO);
            return imageRefused(response, model);
        }

        try {
            GridCell resolved = GridCell.resolve(area, upload);
            IdentifyRow row = new IdentifyRow(upload, target, null, null, StringUtils.defaultIfBlank(location, null), area);
            methodObserver.state(s -> s
                    .valueObjectOrNull(resolved, "resolved")
                    .valueObject(row, "row"))
                    .throwWhenInvalid();
            journalCommand.sightings().recordIdentified(naturalist, List.of(), List.of(), observedOn, null, null, resolved, notes, row);
        } catch (TooManyPendingIdentificationsException tooMany) {
            // counted where it was thrown; nothing was stored
            methodObserver.refused("pendingWithinLimit").observe(Level.INFO);
            return "redirect:/identify?limit=" + WAITING_LIMIT;
        } catch (ImageRefusedException unstorable) {
            // the store refused the photo's body (counted there) -- nothing is stored
            methodObserver.refused("photoStorable").observe(Level.INFO);
            return imageRefused(response, model);
        } catch (BulkheadFullException busy) {
            // the store's write cap is full: nothing is stored, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return "redirect:/identify?limit=" + BUSY_LIMIT;
        } catch (RuntimeException failure) {
            if (!storeTimedOut(failure)) {
                methodObserver.noticeError("sightingRecord", failure, Handling.RETHROWN);
                throw failure;
            }
            // the store's write took too long (counted by the timeout): nothing is stored, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return "redirect:/identify?limit=" + BUSY_LIMIT;
        }
        // the model is asked later, off the request: the journal says it was submitted
        redirectAttributes.addFlashAttribute(SUBMITTED_ATTRIBUTE, true);
        return "redirect:/journal";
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
     * Answers an image the identify edge refused (not a JPEG/PNG/WebP, oversize, a header or body that does not decode,
     * or a photo vision cannot read) with the identify form and {@code 422}, not a redirect, so the request metric's
     * {@code uri} and {@code status} show which edge a bad image came through (J2, Pat 2026-12-10).
     */
    private static String imageRefused(HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        model.addAttribute("error", "image");
        return FORM;
    }
}
