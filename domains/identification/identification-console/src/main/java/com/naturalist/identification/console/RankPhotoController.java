package com.naturalist.identification.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.ParticipantCandidate;
import com.naturalist.ecology.journal.ParticipantQuery;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import com.naturalist.identification.CorrectionLinks;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.RankPhoto;
import com.naturalist.identification.RankPhotoCommand;
import com.naturalist.identification.RankPhotoMover;
import com.naturalist.identification.RankPhotoQuery;
import com.naturalist.identification.RankPhotoRefused;
import com.naturalist.identification.RankPhotoTarget;
import com.naturalist.identification.SightedAs;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The page that moves a catalogue photo to the organism it really shows, for every organism domain. The rank the photo
 * is on now is in the address ({@code ?domain=plants&rank=SPECIES&name=aristolochia-californica}), on the form and on
 * the post. Who may move it is {@link RankPhotoCommand}'s and {@link RankPhotoQuery}'s rule: anyone else, like a
 * malformed address, gets the not-found page.
 */
@Controller
@RequestMapping("/rank-photos")
public class RankPhotoController {

    private static final Observer observer = Observer.forClass(RankPhotoController.class);

    // Written by the app's NaturalistHeaderInterceptor (same literals, by convention).
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";
    private static final String ADMIN_ATTRIBUTE = "naturalistAdmin";

    /** Flash attribute: the sentence the organism's page shows once a photo has moved to it. */
    static final String NOTICE_ATTRIBUTE = "photoNotice";

    /** Separates the parts of an organism the form posts, {@code domain|rank|name}. */
    private static final String SEPARATOR = "|";

    /** The most organisms the search offers at once. */
    private static final int SEARCH_LIMIT = 10;

    /** The longest search term passed to the catalogue; anything longer is cut. */
    private static final int SEARCH_TERM_LIMIT = 100;

    private static final String ONE_TARGET = "Choose an organism or give its EOL page, not both.";
    private static final String BAD_LINKS = "Give exactly one EOL page, and at most ten links in all.";
    private static final String BAD_DAY = "Give the day it was seen, not a day to come.";
    private static final String LONG_PLACE =
            "Say where in at most " + IdentificationCommand.MAX_LOCATION_LENGTH + " characters.";
    private static final String LONG_NOTES =
            "Notes can be at most " + OrganismObservation.MAX_NOTES_LENGTH + " characters.";
    private static final String NOT_MOVED = "The photo was not moved. Try again.";

    private final RankPhotoCommand rankPhotoCommand;
    private final RankPhotoQuery rankPhotoQuery;
    private final ParticipantQuery participantQuery;
    private final ParticipantRefCodec codec;
    private final EntityRefLinker linker;

    RankPhotoController(RankPhotoCommand rankPhotoCommand, RankPhotoQuery rankPhotoQuery,
                        ParticipantQuery participantQuery, ParticipantRefCodec codec, EntityRefLinker linker) {
        this.rankPhotoCommand = rankPhotoCommand;
        this.rankPhotoQuery = rankPhotoQuery;
        this.participantQuery = participantQuery;
        this.codec = codec;
        this.linker = linker;
    }

    /** What the address asks for: a photo on a rank, and who asks. {@code rank} is the address's own word for it. */
    private record Asked(RankPhotoMover mover, PhotoId photo, EntityRef from, String rank) {
    }

    /** What was typed into the form; empty for a field that was not posted. */
    private record Typed(String to, String search, String links, String seenOn, String where, String notes) {

        private static Typed of(@Nullable String to, @Nullable String search, @Nullable String links,
                                @Nullable String seenOn, @Nullable String where, @Nullable String notes) {
            return new Typed(StringUtils.defaultString(to), StringUtils.defaultString(search),
                    StringUtils.defaultString(links), StringUtils.defaultString(seenOn),
                    StringUtils.defaultString(where), StringUtils.defaultString(notes));
        }

        /** What the search box shows: the chosen organism, or what was typed when none is chosen. */
        String searchText() {
            return to.isBlank() ? search : words(StringUtils.substringAfterLast(to, SEPARATOR));
        }
    }

    /**
     * The photo of one post, read at most once: the command's own read is kept, and only a refusal that came before it
     * reads the photo here, to show the form again.
     */
    private final class MovedPhoto {

        private final Asked asked;
        private @Nullable RankPhoto kept;

        private MovedPhoto(Asked asked) {
            this.asked = asked;
        }

        private RankPhoto keep(RankPhoto found) {
            kept = found;
            return found;
        }

        private Optional<RankPhoto> read() {
            return kept != null ? Optional.of(kept) : movable(asked);
        }
    }

    @GetMapping("/{photo}/move")
    String form(@PathVariable(required = false) @Nullable PhotoId photo,
                @RequestParam(name = "domain", required = false) @Nullable String domain,
                @RequestParam(name = "rank", required = false) @Nullable String rank,
                @RequestParam(name = "name", required = false) @Nullable String name,
                HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("form");
        Optional<Asked> asked = asked(methodObserver, photo, domain, rank, name, request);
        if (asked.isEmpty()) {
            return notFound(response);
        }
        Optional<RankPhoto> found = movable(asked.get());
        if (found.isEmpty()) {
            return notFound(response);
        }
        RankPhoto.Sighted sighted = found.get().sighted();
        String seenOn = sighted == null ? "" : day(sighted.observedOn()).toString();
        return show(model, asked.get(), found.get(), new Typed("", "", "", seenOn, "", ""), "");
    }

    /**
     * Moves the photo to {@code to}, a {@code domain|rank|name} the search wrote, or to the organism of the EOL page in
     * {@code links}, and lands on that organism's page. A refusal shows the form again with what was typed.
     *
     * <p>The photo is not read here first: the command hands over the one it found. The same move submitted again after
     * the first has finished lands on the same page; nothing here guards two posts that overlap, which the form's
     * script prevents by disabling its button.
     */
    @PostMapping("/{photo}/move")
    String move(@PathVariable(required = false) @Nullable PhotoId photo,
                @RequestParam(name = "domain", required = false) @Nullable String domain,
                @RequestParam(name = "rank", required = false) @Nullable String rank,
                @RequestParam(name = "name", required = false) @Nullable String name,
                @RequestParam(name = "to", required = false) @Nullable String to,
                @RequestParam(name = "search", required = false) @Nullable String search,
                @RequestParam(name = "links", required = false) @Nullable String links,
                @RequestParam(name = "seenOn", required = false) @Nullable String seenOn,
                @RequestParam(name = "where", required = false) @Nullable String where,
                @RequestParam(name = "notes", required = false) @Nullable String notes,
                HttpServletRequest request, HttpServletResponse response, Model model,
                RedirectAttributes redirectAttributes) {
        MethodObserver methodObserver = observer.forMethod("move");
        Optional<Asked> read = asked(methodObserver, photo, domain, rank, name, request);
        if (read.isEmpty()) {
            return notFound(response);
        }
        Asked asked = read.get();
        // a search term longer than the search takes is shown again as it was searched: cut
        String searched = methodObserver.arguments(i -> i
                .maxLength(search, SEARCH_TERM_LIMIT, "search"))
                .observe(Level.INFO)
                .whenValid(() -> search)
                .otherwise(() -> StringUtils.left(search, SEARCH_TERM_LIMIT));
        Typed typed = Typed.of(to, searched, links, seenOn, where, notes);
        MovedPhoto photoToMove = new MovedPhoto(asked);
        Function<String, String> refuse = refusal -> refused(model, response, photoToMove, typed, refusal);

        // TARGET -- an organism or an EOL page
        boolean byOrganism = !typed.to().isBlank();
        boolean byPage = !typed.links().isBlank();
        if (methodObserver.arguments(i -> i
                .isTrue(byOrganism != byPage, "toOrLinks"))
                .observe(Level.INFO)
                .isNotValid()) {
            return refuse.apply(ONE_TARGET);
        }
        RankPhotoTarget target;
        if (byOrganism) {
            EntityRef chosen = refOf(typed.to());
            if (methodObserver.arguments(i -> i
                    .valueObject(chosen, "to"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                return refuse.apply(ONE_TARGET);
            }
            target = new RankPhotoTarget.Organism(chosen);
        } else {
            // a typo in the links is expected traffic: answered here, before parse would refuse it
            Set<String> broken = CorrectionLinks.brokenRules(typed.links());
            if (methodObserver.arguments(i -> CorrectionLinks.RULES.forEach(rule -> i
                    .isTrue(!broken.contains(rule), rule)))
                    .observe(Level.INFO)
                    .isNotValid()) {
                return refuse.apply(BAD_LINKS);
            }
            target = new RankPhotoTarget.Page(CorrectionLinks.parse(typed.links()));
        }
        methodObserver.state(s -> s
                .valueObject(target, "target"))
                .throwWhenInvalid();

        // SIGHTING -- the form posts a day only for a photo that has a sighting
        LocalDate seen = null;
        if (seenOn != null) {
            try {
                seen = LocalDate.parse(seenOn.strip());
            } catch (DateTimeParseException unreadable) {
                methodObserver.refused("seenOn")
                        .observe(Level.INFO);
                return refuse.apply(BAD_DAY);
            }
        }
        String location = StringUtils.trimToNull(typed.where());
        if (methodObserver.arguments(i -> i
                .maxLength(location, IdentificationCommand.MAX_LOCATION_LENGTH, "where"))
                .observe(Level.INFO)
                .isNotValid()) {
            return refuse.apply(LONG_PLACE);
        }
        String newNotes = StringUtils.trimToNull(typed.notes());
        if (methodObserver.arguments(i -> i
                .maxLength(newNotes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .observe(Level.INFO)
                .isNotValid()) {
            return refuse.apply(LONG_NOTES);
        }
        LocalDate day = seen;

        EntityRef landed;
        try {
            landed = rankPhotoCommand.reidentify(asked.mover(), asked.from(), asked.photo(), target,
                    found -> seenAs(photoToMove.keep(found), day, location, newNotes));
        } catch (RankPhotoRefused refused) {
            methodObserver.refused("photoMovable")
                    .observe(Level.INFO);
            return switch (refused.reason()) {
                case NOT_FOUND -> notFound(response);
                case SAME_RANK -> refuse.apply("The photo is already on that page.");
                case NOT_CATALOGUED ->
                    refuse.apply("That organism is not in the catalogue. Give its EOL page instead.");
                case DAY_MISSING, DAY_TO_COME -> refuse.apply(BAD_DAY);
            };
        } catch (IdentificationRefused refused) {
            methodObserver.refused("pageIdentifiable")
                    .observe(Level.INFO);
            return refuse.apply(switch (refused.reason()) {
                case UNKNOWN_PAGE -> "EOL has no such page.";
                case RANK_NOT_IDENTIFIABLE -> "That EOL page must be an order, family, genus or species.";
                case NO_RECEIVER -> "That EOL page is not an insect, arachnid, bird, reptile or plant.";
                // the command never refuses a move for these
                case RATE_LIMITED, BUDGET_EXHAUSTED, BUSY, UNPLACEABLE, NEEDS_VISION -> NOT_MOVED;
            });
        } catch (RuntimeException failed) {
            // a receiver, the model or a keeper failed, and they share no narrower type: the same form finishes a move
            // that failed part way
            methodObserver.noticeError("reidentify", failed, Handling.SWALLOWED);
            return refuse.apply(NOT_MOVED);
        }
        redirectAttributes.addFlashAttribute(NOTICE_ATTRIBUTE, "Photo moved from " + nameOf(asked.from()) + ".");
        return "redirect:" + pageOf(landed);
    }

    /**
     * The organisms matching {@code q}, at any rank, with the value the form posts back; at most
     * {@value #SEARCH_LIMIT}. The journal's own search refuses an admin, who is no naturalist; this one answers both.
     */
    @GetMapping("/organisms")
    ResponseEntity<List<RankPhotoViews.OrganismChoice>> organisms(
            @RequestParam(name = "q", required = false) @Nullable String q, HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("organisms");
        RankPhotoMover caller = caller(request);
        if (methodObserver.state(s -> s
                .valueObject(caller, "caller"))
                .observe(Level.INFO)
                .isNotValid()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore()).build();
        }
        if (methodObserver.arguments(i -> i
                .notBlank(q, "q"))
                .observe(Level.INFO)
                .isNotValid()) {
            return found(List.of());
        }
        // a search term is a few words: a longer one is cut, not searched
        String term = StringUtils.left(StringUtils.strip(q), SEARCH_TERM_LIMIT);
        return found(participantQuery.search(term, SEARCH_LIMIT).stream()
                .filter(methodObserver.validState(Level.WARN, (s, candidate) -> s.valueObject(candidate, "candidate")))
                .map(RankPhotoController::choiceOf)
                .toList());
    }

    private static ResponseEntity<List<RankPhotoViews.OrganismChoice>> found(
            List<RankPhotoViews.OrganismChoice> choices) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_JSON)
                .body(choices);
    }

    // ---- reading the request ----------------------------------------------------------------------------------

    /** The photo, rank and caller of a request; empty, counted at INFO, when one of them cannot be read. */
    private Optional<Asked> asked(MethodObserver methodObserver, @Nullable PhotoId photo, @Nullable String domain,
                                  @Nullable String rank, @Nullable String name, HttpServletRequest request) {
        RankPhotoMover mover = caller(request);
        if (methodObserver.state(s -> s
                .valueObject(mover, "mover"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        if (methodObserver.arguments(i -> i
                .entityId(photo, "photo")
                .notBlank(domain, "domain")
                .notBlank(rank, "rank")
                .kebabFormat(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        EntityRef from = codec.resolve(domain, rank, name);
        return methodObserver.arguments(i -> i
                .valueObject(from, "from"))
                .observe(Level.INFO)
                .whenValid(() -> Optional.of(new Asked(mover, photo, from, rank)))
                .otherwise(Optional::empty);
    }

    /** Who asks, as an admin, a naturalist or both; not valid when neither. */
    private static RankPhotoMover caller(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return new RankPhotoMover(Boolean.TRUE.equals(request.getAttribute(ADMIN_ATTRIBUTE)),
                slug instanceof String s && !s.isBlank() ? NaturalistName.of(s) : null);
    }

    /** The photo as it is on the old rank; empty when it is not there or the caller may not move it. */
    private Optional<RankPhoto> movable(Asked asked) {
        return rankPhotoQuery.find(asked.mover(), asked.from(), asked.photo())
                .filter(observer.validState("movable", Level.WARN, (s, rankPhoto) -> s
                        .readModel(rankPhoto, "rankPhoto")));
    }

    /** The organism a posted {@code domain|rank|name} names; null when it names none. */
    private @Nullable EntityRef refOf(String posted) {
        String[] parts = StringUtils.splitPreserveAllTokens(posted, SEPARATOR);
        return parts.length == 3 ? codec.resolve(parts[0], parts[1], parts[2]) : null;
    }

    /**
     * What is said of the sighting of the photo as found: the old instant when the day is unchanged, else the start of
     * the new day in the garden. Null when the photo has no sighting or no day was posted; the command decides whether
     * that is right, and refuses a day to come.
     */
    private static @Nullable SightedAs seenAs(RankPhoto found, @Nullable LocalDate seen, @Nullable String location,
                                              @Nullable String notes) {
        RankPhoto.Sighted sighted = found.sighted();
        if (sighted == null || seen == null) {
            return null;
        }
        Instant observedOn = seen.equals(day(sighted.observedOn())) ? sighted.observedOn()
                : seen.atStartOfDay(JournalSettings.GARDEN).toInstant();
        return new SightedAs(observedOn, location, notes);
    }

    private static LocalDate day(Instant instant) {
        return LocalDate.ofInstant(instant, JournalSettings.GARDEN);
    }

    // ---- answering --------------------------------------------------------------------------------------------

    /** The form again with what was typed and why it was refused; not found when there is no photo to show. */
    private String refused(Model model, HttpServletResponse response, MovedPhoto photo, Typed typed, String refusal) {
        return photo.read()
                .map(rankPhoto -> show(model, photo.asked, rankPhoto, typed, refusal))
                .orElseGet(() -> notFound(response));
    }

    private String show(Model model, Asked asked, RankPhoto rankPhoto, Typed typed, String refusal) {
        RankPhoto.Sighted sighted = rankPhoto.sighted();
        String photo = NamedValues.value(asked.photo()).toString();
        String action = "/rank-photos/" + photo + "/move?domain=" + asked.from().domain().value() + "&rank="
                + asked.rank() + "&name=" + asked.from().displayLabel();
        model.addAttribute("form", new RankPhotoViews.MoveForm(photo, action, nameOf(asked.from()),
                pageOf(asked.from()), refusal, typed.to(), typed.searchText(),
                typed.links(), sighted == null ? null : new RankPhotoViews.SightingFields(typed.seenOn(),
                        typed.where(), typed.notes(), StringUtils.defaultString(sighted.location()),
                        StringUtils.defaultString(sighted.notes()))));
        return "identification/movePhoto";
    }

    /** The one 404: for a malformed address, a photo that is not there, and one the caller may not move. */
    private static String notFound(HttpServletResponse response) {
        response.setStatus(HttpStatus.NOT_FOUND.value());
        return "identification/not-found";
    }

    /** An organism's page; the home page, counted at WARN, when no console has one for it. */
    private String pageOf(EntityRef organism) {
        String page = linker.linkFor(organism);
        return observer.state("pageOf", s -> s
                .notNull(page, "page"))
                .observe(Level.WARN)
                .whenValid(() -> page)
                .otherwise(() -> "/");
    }

    private static RankPhotoViews.OrganismChoice choiceOf(ParticipantCandidate candidate) {
        EntityRef ref = candidate.ref();
        String domain = ref.domain().value();
        String name = ref.displayLabel();
        return new RankPhotoViews.OrganismChoice(domain, candidate.rank(), name,
                words(name) + " (" + candidate.rank().toLowerCase(Locale.ENGLISH) + ", " + domain + ")",
                String.join(SEPARATOR, domain, candidate.rank(), name));
    }

    /** An organism's scientific name, as its slug spells it: {@code Aristolochia californica}. */
    private static String nameOf(EntityRef organism) {
        return StringUtils.capitalize(words(organism.displayLabel()));
    }

    private static String words(String slug) {
        return slug.replace('-', ' ');
    }
}
