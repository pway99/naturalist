package com.naturalist.identification.console;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.IdentifiedSighting;
import com.naturalist.ecology.journal.IdentifyRow;
import com.naturalist.ecology.journal.JournalCommand;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.vision.UnreadableImageException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The shared identify page: a photo and what to identify in it go to the naturalist's journal, which identifies it
 * and records a private sighting of the identified organism with the photo tagged; the naturalist lands on that
 * sighting, or sees why the identification was not kept. Nothing reaches a public page from here.
 */
@Controller
@RequestMapping("/identify")
public class IdentificationController {

    private static final Observer observer = Observer.forClass(IdentificationController.class);

    // Written by the app's NaturalistHeaderInterceptor (same literal, by convention).
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    private static final String FORM = "identification/identify";

    private static final String NOT_KEPT = "identification/not-kept";

    /** The not-kept page's reason for an answer EOL placed outside every part of the tree the site keeps. */
    private static final String UNPLACEABLE_REASON = "UNPLACEABLE";

    /**
     * The {@code limit} values this page has copy for: the ones {@link #identify} and the app's rate filter redirect
     * with ({@code RATE}, {@code BUSY}) and the budget's limit kinds ({@code usage.LimitKind}'s names, which a budget
     * refusal carries as its detail).
     */
    private static final Set<String> KNOWN_LIMITS = Set.of("RATE", "BUSY", "PER_USER", "DAILY", "MONTHLY", "CREDITS");

    /** The {@code error} values {@link #identify} redirects with. */
    private static final Set<String> KNOWN_ERRORS = Set.of("target", "notes", "area", "image");

    /** Flash attribute: the model's routing note, shown once on the new sighting's page (the journal's name). */
    static final String ROUTED_ATTRIBUTE = "routed";

    /** Flash attribute: true when EOL could not check the answer, so the model's own names placed it. */
    static final String NOT_CHECKED_ATTRIBUTE = "routedNotCheckedAgainstEol";

    /** The not-kept page's name for an answer with neither a common nor a scientific name. */
    private static final String UNNAMED = "this organism";

    private final JournalCommand journalCommand;
    private final ImageStore imageStore;

    public IdentificationController(JournalCommand journalCommand, ImageStore imageStore) {
        this.journalCommand = Objects.requireNonNull(journalCommand, "journalCommand");
        this.imageStore = Objects.requireNonNull(imageStore, "imageStore");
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
        if (methodObserver.state(i -> i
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
        if (methodObserver.state(i -> i
                .valueObject(upload, "upload"))
                .observe(Level.INFO)
                .isNotValid()) {
            // The upload is not a JPEG/PNG/WebP (or is oversize) -- nothing is stored.
            return imageRefused(response, model);
        }

        try {
            imageStore.requireStorable(upload);
        } catch (InvariantViolationException unstorable) {
            // A valid JPEG/PNG/WebP the store cannot use (undecodable, or a declared pixel bomb) -- nothing is stored.
            return imageRefused(response, model);
        }

        IdentifiedSighting outcome;
        try {
            outcome = journalCommand.sightings().recordIdentified(me.get(), List.of(), List.of(), observedOn, null,
                    null, GridCell.resolve(area, upload), notes, new IdentifyRow(upload, target, null, null, StringUtils.defaultIfBlank(location, null),
                            area));
        } catch (IdentificationRefused refused) {
            // The rate gate, the bulkheads and the budget refuse before any vision call; "RATE" is a UI-only
            // query-param string, and a budget refusal's detail is the exhausted limit kind's name (DAILY, MONTHLY...).
            return switch (refused.reason()) {
                case RATE_LIMITED -> "redirect:/identify?limit=RATE";
                case BUDGET_EXHAUSTED -> "redirect:/identify?limit=" + refused.detail();
                case BUSY -> "redirect:/identify?limit=BUSY";
                // after the vision call: the model and EOL disagree on what it is, and the identification is spent
                case UNPLACEABLE -> notKept(UNPLACEABLE_REASON, target.strip(), null, model);
                // a correction's refusals: an identification never raises them, so one here is a fault
                case UNKNOWN_PAGE, RANK_NOT_IDENTIFIABLE, NO_RECEIVER, NEEDS_VISION -> {
                    methodObserver.noticeError("recordIdentified", refused, Handling.RETHROWN);
                    throw refused;
                }
            };
        } catch (ImageRefusedException unstorable) {
            // the store refused the photo's body (counted there), before any budget was reserved -- nothing is stored
            return imageRefused(response, model);
        } catch (UnreadableImageException unreadable) {
            // vision could not read the photo (counted there); the reservation stays spent and the pipeline deleted
            // the stored upload -- the same answer as a photo the store refuses
            return imageRefused(response, model);
        }

        if (methodObserver.state(i -> i
                .valueObject(outcome, "outcome"))
                .observe(Level.WARN)
                .isNotValid()) {
            // an outcome the journal built that breaks its rules degrades rather than failing the page: a recorded
            // sighting whose id cannot be trusted lands on the journal with no banner; anything else is shown as not
            // kept, without the answer
            if (outcome instanceof IdentifiedSighting.Recorded) {
                return "redirect:/journal";
            }
            String reason = outcome instanceof IdentifiedSighting.NotKept notKept && notKept.reason() != null
                    ? notKept.reason().strip() : "";
            model.addAttribute("reason", reason);
            model.addAttribute("target", target.strip());
            return NOT_KEPT;
        }
        return switch (outcome) {
            case IdentifiedSighting.Recorded recorded -> sighting(recorded, redirectAttributes);
            case IdentifiedSighting.NotKept notKept -> notKept(notKept.reason(), target.strip(), notKept, model);
        };
    }

    /**
     * The new sighting's page in the naturalist's own journal. The model's routing note, when the pipeline says it
     * applies, travels as a flash attribute, so the sighting page shows it once and no link can carry text of its own
     * into the banner.
     */
    private static String sighting(IdentifiedSighting.Recorded recorded, RedirectAttributes redirectAttributes) {
        if (StringUtils.isNotBlank(recorded.routingNote())) {
            redirectAttributes.addFlashAttribute(ROUTED_ATTRIBUTE, recorded.routingNote());
        }
        if (Boolean.FALSE.equals(recorded.checkedAgainstEol())) {
            redirectAttributes.addFlashAttribute(NOT_CHECKED_ATTRIBUTE, true);
        }
        return "redirect:/journal/sightings/" + NamedValues.value(recorded.id());
    }

    /**
     * The reply that was not kept: why, the model's answer and EOL's placement when there are any ({@code answer} is
     * null for an unplaceable refusal, which carries none). An answer is shown when the model gave one: a blank
     * common name is a valid reply, so the page names the organism by its scientific name instead, or as
     * {@value #UNNAMED} when it has neither.
     */
    private static String notKept(String reason, String target, IdentifiedSighting.@Nullable NotKept answer,
                                  Model model) {
        model.addAttribute("reason", reason);
        model.addAttribute("target", target);
        if (answer == null) {
            return NOT_KEPT;
        }
        model.addAttribute("addressSeen", answer.addressSeen());
        model.addAttribute("modelNote", answer.modelNote());
        boolean named = StringUtils.isNotBlank(answer.commonName());
        boolean answered = named || StringUtils.isNotBlank(answer.scientificName())
                || StringUtils.isNotBlank(answer.evidence()) || answer.eolLineage() != null;
        if (answered) {
            String scientificName = StringUtils.defaultIfBlank(answer.scientificName(), null);
            model.addAttribute("commonName", named ? answer.commonName()
                    : Objects.requireNonNullElse(scientificName, UNNAMED));
            model.addAttribute("scientificName", named ? scientificName : null);
            model.addAttribute("evidence", StringUtils.defaultIfBlank(answer.evidence(), null));
            model.addAttribute("placementLine", answer.eolLineage() == null ? null
                    : String.join(" › ", answer.eolLineage()));
        }
        return NOT_KEPT;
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
