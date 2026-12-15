package com.naturalist.identification.console;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.vision.ImageMetadata;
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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The shared identify page: a photo and what to identify in it go to the {@link IdentificationCommand}, and the
 * naturalist lands on the identified rank's page in whichever domain kept it, or sees why it was not kept.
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

    /** The not-kept page's name for an answer with neither a common nor a scientific name. */
    private static final String UNNAMED = "this organism";

    /**
     * The {@code limit} values this page has copy for: the ones {@link #identify} and the app's rate filter redirect
     * with ({@code RATE}, {@code BUSY}) and the budget's limit kinds ({@code usage.LimitKind}'s names, which a budget
     * refusal carries as its detail).
     */
    private static final Set<String> KNOWN_LIMITS = Set.of("RATE", "BUSY", "PER_USER", "DAILY", "MONTHLY", "CREDITS");

    /** The {@code error} values {@link #identify} redirects with. */
    private static final Set<String> KNOWN_ERRORS = Set.of("target", "notes", "area", "image");

    /** Flash attribute: the model's routing note, shown once on the landing rank page. */
    static final String ROUTED_ATTRIBUTE = "routed";

    /** Flash attribute: true when EOL could not check the answer, so the model's own names placed it. */
    static final String NOT_CHECKED_ATTRIBUTE = "routedNotCheckedAgainstEol";

    private final IdentificationCommand identificationCommand;
    private final EntityRefLinker linker;
    private final ImageStore imageStore;

    public IdentificationController(IdentificationCommand identificationCommand, EntityRefLinker linker,
                                    ImageStore imageStore) {
        this.identificationCommand = Objects.requireNonNull(identificationCommand, "identificationCommand");
        this.linker = Objects.requireNonNull(linker, "linker");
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
                        .maxLength(target.strip(), IdentificationCommand.MAX_TARGET_LENGTH, "target")))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/identify?error=target";
        }
        if (methodObserver.arguments(i -> i
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:/identify?error=notes";
        }

        Instant capturedInstant = null;
        if (StringUtils.isNotBlank(capturedAt)) {
            try {
                capturedInstant = Instant.parse(capturedAt);
            } catch (DateTimeParseException unparsable) {
                // an unreadable capture time is caller input we carry on without: counted, identified with none
                methodObserver.refused("capturedAt").observe(Level.INFO);
            }
        }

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

        IdentificationOutcome outcome;
        try {
            outcome = identificationCommand.identify(upload, new ImageMetadata(location, capturedInstant), me.get(),
                    target, notes, area);
        } catch (IdentificationRefused refused) {
            // The rate gate, the bulkheads and the budget refuse before any vision call; "RATE" is a UI-only
            // query-param string, and a budget refusal's detail is the exhausted limit kind's name (DAILY, MONTHLY...).
            return switch (refused.reason()) {
                case RATE_LIMITED -> "redirect:/identify?limit=RATE";
                case BUDGET_EXHAUSTED -> "redirect:/identify?limit=" + refused.detail();
                case BUSY -> "redirect:/identify?limit=BUSY";
                // after the vision call: the model and EOL disagree on what it is, and the identification is spent
                case UNPLACEABLE -> notKept(methodObserver, UNPLACEABLE_REASON, target.strip(), null, null, null, null,
                        model);
            };
        } catch (ImageRefusedException unstorable) {
            // the store refused the photo's body (counted there), before any budget was reserved -- nothing is stored
            return imageRefused(response, model);
        } catch (UnreadableImageException unreadable) {
            // vision could not read the photo (counted there); the reservation stays spent and the command deleted the
            // stored upload -- the same answer as a photo the store refuses
            return imageRefused(response, model);
        }

        if (methodObserver.state(i -> i
                .valueObject(outcome, "outcome"))
                .observe(Level.WARN)
                .isNotValid()) {
            // an outcome our own command built that breaks its rules degrades rather than failing the page: a kept
            // photo still lands on its rank (or the home page) with no banner, since the banner's parts cannot be
            // trusted; anything else is shown as not kept, without the answer and placement lines
            if (outcome instanceof IdentificationOutcome.Received received) {
                return landing(methodObserver, received, redirectAttributes, false);
            }
            String reason = outcome instanceof IdentificationOutcome.NotKept notKept && notKept.reason() != null
                    ? notKept.reason().name() : "";
            return notKept(methodObserver, reason, target.strip(), null, null, null, null, model);
        }
        return switch (outcome) {
            case IdentificationOutcome.Received received -> landing(methodObserver, received, redirectAttributes, true);
            case IdentificationOutcome.NotKept notKept -> notKept(methodObserver, notKept.reason().name(),
                    target.strip(), notKept.answer(), notKept.placement(), notKept.addressSeen(), notKept.modelNote(),
                    model);
        };
    }

    /**
     * The identified rank's page. The model's routing note, when the pipeline says it applies, and the mark that EOL
     * could not check the answer travel as flash attributes, so the rank page shows them once and no link can carry
     * text of its own into the banner. A rank no console links (none should) lands on the home page: the photo is
     * kept either way. {@code banners} is false for an outcome that failed its rules: it lands with no flash.
     */
    private String landing(MethodObserver methodObserver, IdentificationOutcome.Received received,
                           RedirectAttributes redirectAttributes, boolean banners) {
        String page = linker.linkFor(received.landing());
        if (methodObserver.state(i -> i
                .notNull(page, "landingLinked"))
                .observe(Level.WARN)
                .isNotValid()) {
            return "redirect:/";
        }
        if (!banners) {
            return "redirect:" + page;
        }
        if (StringUtils.isNotBlank(received.routingNote())) {
            redirectAttributes.addFlashAttribute(ROUTED_ATTRIBUTE, received.routingNote());
        }
        if (Boolean.FALSE.equals(received.checkedAgainstEol())) {
            redirectAttributes.addFlashAttribute(NOT_CHECKED_ATTRIBUTE, true);
        }
        return "redirect:" + page;
    }

    /** The reply that was not kept: why, the model's answer and EOL's placement when there are any. */
    private static String notKept(MethodObserver methodObserver, String reason, String target,
                                  @Nullable ProposedAnswer answer,
                                  @Nullable EolPlacement placement, @Nullable String addressSeen,
                                  @Nullable String modelNote, Model model) {
        model.addAttribute("reason", reason);
        model.addAttribute("target", target);
        model.addAttribute("addressSeen", addressSeen);
        model.addAttribute("modelNote", modelNote);
        if (answer != null) {
            // a blank common name is a valid reply: the page names the organism by its scientific name instead
            @Nullable String scientificName = scientificName(methodObserver, answer);
            boolean named = StringUtils.isNotBlank(answer.commonName());
            model.addAttribute("commonName", named ? answer.commonName()
                    : Objects.requireNonNullElse(scientificName, UNNAMED));
            model.addAttribute("scientificName", named ? scientificName : null);
            model.addAttribute("evidence", answer.evidence());
            model.addAttribute("placementLine", placementLine(methodObserver, placement));
        }
        return NOT_KEPT;
    }

    /**
     * The deepest name the model proposed, or null when it proposed none. The answer was observed with its kind by
     * the caller, so only the part read here is checked (M14), through the caller's {@code methodObserver}.
     */
    private static @Nullable String scientificName(MethodObserver methodObserver, ProposedAnswer answer) {
        if (methodObserver.state(i -> i
                .notNull(answer.lineage(), "answerLineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        List<Map.Entry<EolRank, String>> names = answer.lineage().deepestFirst();
        return names.isEmpty() ? null : names.getFirst().getValue();
    }

    /**
     * EOL's lineage for the placed taxon, root first, or null when EOL placed nothing ({@code placement} is null when
     * EOL could not be asked, and an unplaced one has no lineage). A placed taxon without a lineage or its steps is
     * counted through the caller's {@code methodObserver} and shown as not placed.
     */
    private static @Nullable String placementLine(MethodObserver methodObserver, @Nullable EolPlacement placement) {
        if (placement == null || !placement.isPlaced()) {
            return null;
        }
        if (methodObserver.state(i -> i
                .notNull(placement.lineage(), "placementLineage")
                .whenNotNull(placement.lineage(), c -> c.notNull(placement.lineage().steps(), "placementSteps")))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return placement.lineage().steps().stream()
                .map(EolLineage.Step::canonicalName)
                .collect(Collectors.joining(" › "));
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
