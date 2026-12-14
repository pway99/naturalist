package com.naturalist.ecology.console;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.SearchHit;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.Named;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.WatchId;
import com.naturalist.ecology.log.ConditionQuery;
import com.naturalist.ecology.log.Conditions;
import com.naturalist.ecology.log.EntryNotFoundException;
import com.naturalist.ecology.log.Interaction;
import com.naturalist.ecology.log.InteractionKind;
import com.naturalist.ecology.log.LogCommand;
import com.naturalist.ecology.log.LogConditions;
import com.naturalist.ecology.log.LogCursor;
import com.naturalist.ecology.log.LogQuery;
import com.naturalist.ecology.log.LogSettings;
import com.naturalist.ecology.log.Participant;
import com.naturalist.ecology.log.ParticipantRefCodec;
import com.naturalist.ecology.log.Pattern;
import com.naturalist.ecology.log.PatternQuery;
import com.naturalist.ecology.log.PatternSubject;
import com.naturalist.ecology.log.Sighting;
import com.naturalist.ecology.log.SightingPhoto;
import com.naturalist.ecology.log.Story;
import com.naturalist.ecology.log.UnknownParticipantException;
import com.naturalist.ecology.log.UnknownZoneException;
import com.naturalist.ecology.log.Watch;
import com.naturalist.exception.InvariantViolationException;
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
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.taxonomy.RankName;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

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
import java.util.UUID;
import java.util.Set;

/**
 * A naturalist's private log: the dated list, the sighting, watch and story pages with their forms, the photo
 * upload, the patterns over their own entries, and the participant picker the forms use.
 *
 * <p>Everything here is the signed-in naturalist's own. Every page and POST that takes an id reads it through
 * an owner-scoped query or a command that checks the owner, and a missing id and another naturalist's id are
 * answered by the same {@code 404} page with the same body: it names nothing, and no refusal's constraint
 * name is ever sent to the client. Reads of the log never throw: a failed condition lookup is counted and the
 * page shows no conditions.
 */
@Controller
@RequestMapping("/log")
public class LogController {

    private static final Observer observer = Observer.forClass(LogController.class);

    /** Written by the app's NaturalistHeaderInterceptor (same literal, by convention). */
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";
    private static final String CSRF_PARAM_ATTRIBUTE = "naturalistCsrfParam";
    private static final String CSRF_TOKEN_ATTRIBUTE = "naturalistCsrfToken";

    /** How many entries one page of {@code /log} shows, across all three kinds. */
    static final int LIST_PAGE_SIZE = PageRequest.console(0).pageSize();

    /** The log's one order: newest first, and at one instant by id. */
    private static final Comparator<Dated> NEWEST_FIRST = Comparator.comparing(Dated::at).reversed()
            .thenComparing(dated -> dated.id().toString());

    /** One list row with the position it holds in the log's order. */
    private record Dated(Instant at, UUID id, LogViews.Row row) {
    }

    /** The most participants the picker offers at once. */
    static final int PICKER_LIMIT = 10;

    /** The longest search term the picker passes to the catalogue; anything longer is cut. */
    static final int PICKER_QUERY_LIMIT = 100;

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter FIELD = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.ENGLISH);
    private static final String GENERIC_REFUSAL = "That could not be saved. Check the fields and try again.";

    private final LogQuery logQuery;
    private final LogCommand logCommand;
    private final ConditionQuery conditionQuery;
    private final PatternQuery patternQuery;
    private final Catalog catalog;
    private final ImageStore imageStore;
    private final ParticipantRefCodec codec;
    private final ZoneQuery zoneQuery;

    LogController(LogQuery logQuery, LogCommand logCommand, ConditionQuery conditionQuery,
                  PatternQuery patternQuery, Catalog catalog, ImageStore imageStore, ParticipantRefCodec codec,
                  ZoneQuery zoneQuery) {
        Objects.requireNonNull(logQuery, "logQuery");
        Objects.requireNonNull(logCommand, "logCommand");
        Objects.requireNonNull(conditionQuery, "conditionQuery");
        Objects.requireNonNull(patternQuery, "patternQuery");
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(imageStore, "imageStore");
        Objects.requireNonNull(codec, "codec");
        Objects.requireNonNull(zoneQuery, "zoneQuery");
        this.logQuery = logQuery;
        this.logCommand = logCommand;
        this.conditionQuery = conditionQuery;
        this.patternQuery = patternQuery;
        this.catalog = catalog;
        this.imageStore = imageStore;
        this.codec = codec;
        this.zoneQuery = zoneQuery;
    }

    // ---- the list ------------------------------------------------------------------------------------------

    @GetMapping
    String list(@RequestParam(name = "before", required = false) String before,
                @RequestParam(name = "beforeId", required = false) String beforeId, HttpServletRequest request,
                Model model) {
        MethodObserver methodObserver = observer.forMethod("list");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        LogCursor cursor = LogForms.cursor(before, beforeId);
        // one read per kind of one more than a page, merged newest first: the page boundary falls between
        // entries of any kind, and the extra one says whether there is an older page
        List<Sighting> sightings = logQuery.sightings().olderThan(me.get(), cursor, LIST_PAGE_SIZE + 1);
        List<Watch> watches = logQuery.watches().olderThan(me.get(), cursor, LIST_PAGE_SIZE + 1);
        List<Story> stories = logQuery.stories().olderThan(me.get(), cursor, LIST_PAGE_SIZE + 1);
        int fetched = sightings.size() + watches.size() + stories.size();

        List<Dated> merged = new ArrayList<>();
        sightings.stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> merged.add(new Dated(each.observedOn(), NamedValues.value(each.id()), row(each))));
        watches.stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "watch")))
                .forEach(each -> merged.add(new Dated(each.startedOn(), NamedValues.value(each.id()), row(each))));
        stories.stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "story")))
                .forEach(each -> merged.add(new Dated(each.writtenOn(), NamedValues.value(each.id()), row(each))));
        merged.sort(NEWEST_FIRST);
        List<Dated> shown = merged.subList(0, Math.min(LIST_PAGE_SIZE, merged.size()));
        boolean hasOlder = fetched > LIST_PAGE_SIZE && !shown.isEmpty();
        String olderHref = "";
        if (hasOlder) {
            Dated last = shown.get(shown.size() - 1);
            olderHref = "/log?before=" + URLEncoder.encode(last.at().toString(), StandardCharsets.UTF_8)
                    + "&beforeId=" + last.id();
        }
        model.addAttribute("log", new LogViews.LogPage(shown.stream().map(Dated::row).toList(), cursor != null,
                olderHref));
        chrome(model, request);
        return "ecology/log";
    }

    // ---- sightings -----------------------------------------------------------------------------------------

    @GetMapping("/sightings/new")
    String newSighting(HttpServletRequest request, Model model) {
        Optional<NaturalistName> me = currentNaturalist(request);
        if (observer.state("newSighting", i -> i.isPresent(me, "signedIn")).observe(Level.INFO).isNotValid()) {
            return LOGIN;
        }
        model.addAttribute("form", new LogViews.SightingForm("/log/sightings/new", "Log a sighting",
                "/log", FIELD.format(ZonedDateTime.now(LogSettings.GARDEN)), List.of(), List.of(),
                places("", ""), "", kinds(), List.of()));
        chrome(model, request);
        return "ecology/sightingForm";
    }

    @PostMapping("/sightings/new")
    String recordSighting(@RequestParam MultiValueMap<String, String> form, HttpServletRequest request,
                          HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("recordSighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        LogForms.Parsed<LogForms.SightingInput> parsed = LogForms.sighting(form, this::refOf);
        if (formRefused(methodObserver, parsed.errors())) {
            return sightingFormAgain(form, parsed.errors(), "/log/sightings/new", "Log a sighting", "/log", request,
                    response, model);
        }
        LogForms.SightingInput input = parsed.value();
        try {
            SightingId id = logCommand.sightings().record(me.get(), input.participants(), input.interactions(),
                    input.observedOn(), input.zone(), input.subZone(), input.notes());
            return "redirect:/log/sightings/" + NamedValues.value(id);
        } catch (UnknownParticipantException unknown) {
            // counted where it was thrown; the naturalist is told in words, never by constraint name
            return sightingFormAgain(form, List.of("An organism in the sighting is not in the catalogue."),
                    "/log/sightings/new", "Log a sighting", "/log", request, response, model);
        } catch (UnknownZoneException unknown) {
            return sightingFormAgain(form, List.of("That zone, or sub-zone, is not one the garden has."),
                    "/log/sightings/new", "Log a sighting", "/log", request, response, model);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown
            return sightingFormAgain(form, List.of(GENERIC_REFUSAL), "/log/sightings/new", "Log a sighting", "/log",
                    request, response, model);
        }
    }

    @GetMapping("/sightings/{id}")
    String sighting(@PathVariable(required = false) SightingId id, @RequestParam(name = "error", required = false) String error,
                    HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("sighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Sighting> found = logQuery.sightings().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Sighting sighting = found.get();
        if (unusable(methodObserver, sighting, "sighting")) {
            return notFound(response);
        }
        List<LogViews.PhotoTile> photos = logQuery.photos().forSightings(Set.of(id)).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "photo")))
                .map(photo -> photoTile(id, photo))
                .toList();
        List<LogViews.Link> stories = logQuery.stories().forSighting(id).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "story")))
                .map(story -> new LogViews.Link(story.title(), "/log/stories/" + NamedValues.value(story.id())))
                .toList();
        List<LogViews.InteractionLine> interactions = sighting.interactions().stream()
                .map(interaction -> new LogViews.InteractionLine(pretty(interaction.subject()),
                        interaction.kind().label(), pretty(interaction.object())))
                .toList();
        model.addAttribute("sighting", new LogViews.SightingPage(NamedValues.value(id).toString(), when(sighting.observedOn()),
                sighting.participants().stream().map(this::participantLine).toList(), interactions,
                place(sighting.zone() == null ? null : NamedValues.value(sighting.zone()),
                        sighting.subZone() == null ? null : NamedValues.value(sighting.subZone())),
                sighting.notes(), conditionsBox(methodObserver, conditionsOf(sighting, null).of(id)), photos, stories,
                errorText(error)));
        chrome(model, request);
        return "ecology/sighting";
    }

    @GetMapping("/sightings/{id}/edit")
    String editSightingForm(@PathVariable(required = false) SightingId id, HttpServletRequest request, HttpServletResponse response,
                            Model model) {
        MethodObserver methodObserver = observer.forMethod("editSightingForm");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Sighting> found = logQuery.sightings().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Sighting sighting = found.get();
        if (unusable(methodObserver, sighting, "sighting")) {
            return notFound(response);
        }
        List<LogViews.ParticipantRow> participants = sighting.participants().stream()
                .map(participant -> new LogViews.ParticipantRow(encode(participant.subject()),
                        pretty(participant.subject()),
                        participant.count() == null ? "" : participant.count().toString(),
                        participant.stage() == null ? "" : participant.stage()))
                .toList();
        List<LogViews.InteractionRow> interactions = sighting.interactions().stream()
                .map(interaction -> new LogViews.InteractionRow(encode(interaction.subject()),
                        interaction.kind().name(), encode(interaction.object())))
                .toList();
        model.addAttribute("form", new LogViews.SightingForm("/log/sightings/" + NamedValues.value(id) + "/edit",
                "Edit this sighting", "/log/sightings/" + NamedValues.value(id),
                FIELD.format(sighting.observedOn().atZone(LogSettings.GARDEN)), participants, interactions,
                places(sighting.zone() == null ? "" : NamedValues.value(sighting.zone()),
                        sighting.subZone() == null ? "" : NamedValues.value(sighting.subZone())),
                sighting.notes() == null ? "" : sighting.notes(), kinds(), List.of()));
        chrome(model, request);
        return "ecology/sightingForm";
    }

    @PostMapping("/sightings/{id}/edit")
    String correctSighting(@PathVariable(required = false) SightingId id, @RequestParam MultiValueMap<String, String> form,
                           HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("correctSighting");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String action = "/log/sightings/" + NamedValues.value(id) + "/edit";
        String cancel = "/log/sightings/" + NamedValues.value(id);
        LogForms.Parsed<LogForms.SightingInput> parsed = LogForms.sighting(form, this::refOf);
        if (formRefused(methodObserver, parsed.errors())) {
            return sightingFormAgain(form, parsed.errors(), action, "Edit this sighting", cancel, request, response,
                    model);
        }
        LogForms.SightingInput input = parsed.value();
        try {
            // the command loads the sighting once, checks its owner and applies the change
            logCommand.sightings().correct(me.get(), id, stored -> stored
                    .withParticipants(input.participants())
                    .withInteractions(input.interactions())
                    .withObservedOn(input.observedOn())
                    .withZone(input.zone())
                    .withSubZone(input.subZone())
                    .withNotes(input.notes()));
            return "redirect:" + cancel;
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
            return notFound(response);
        } catch (UnknownParticipantException unknown) {
            return sightingFormAgain(form, List.of("An organism in the sighting is not in the catalogue."), action,
                    "Edit this sighting", cancel, request, response, model);
        } catch (UnknownZoneException unknown) {
            return sightingFormAgain(form, List.of("That zone, or sub-zone, is not one the garden has."), action,
                    "Edit this sighting", cancel, request, response, model);
        } catch (InvariantViolationException refused) {
            return sightingFormAgain(form, List.of(GENERIC_REFUSAL), action, "Edit this sighting", cancel, request,
                    response, model);
        }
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
            logCommand.sightings().delete(me.get(), id);
            return "redirect:/log";
        } catch (EntryNotFoundException none) {
            // counted where it was thrown; a missing id and another's id are one answer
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
        String back = "/log/sightings/" + NamedValues.value(id);
        byte[] bytes;
        try {
            bytes = imageFile.getBytes();
        } catch (IOException unreadable) {
            // the multipart body could not be read: nothing is stored, the naturalist tries again
            methodObserver.noticeError("multipartRead", unreadable, Handling.SWALLOWED);
            return "redirect:" + back + "?error=image";
        }
        ImageUpload upload = ImageUpload.of(bytes);
        if (methodObserver.state(i -> i
                .valueObject(upload, "upload"))
                .observe(Level.INFO)
                .isNotValid()) {
            // not a JPEG, PNG or WebP, or oversize: nothing is stored
            return photoRefused(id, response, model, request);
        }
        try {
            imageStore.requireStorable(upload);
        } catch (InvariantViolationException unstorable) {
            // a valid format the store cannot use (undecodable, or a declared pixel bomb): nothing is stored
            return photoRefused(id, response, model, request);
        }
        try {
            logCommand.photos().add(me.get(), id, upload);
        } catch (EntryNotFoundException none) {
            // counted where it was thrown
            return notFound(response);
        } catch (ImageRefusedException unstorable) {
            // the store refused the photo's body (counted there): nothing is stored
            return photoRefused(id, response, model, request);
        } catch (BulkheadFullException busy) {
            // the store's write cap is full: nothing is stored, the naturalist tries again
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return "redirect:" + back + "?error=busy";
        }
        return "redirect:" + back;
    }

    @GetMapping("/sightings/{id}/photos/{photoId}")
    ResponseEntity<Resource> photo(@PathVariable(required = false) SightingId id, @PathVariable(required = false) SightingPhotoId photoId,
                                   HttpServletRequest request) {
        return servePhoto(id, photoId, ImageVariant.PHOTO, request);
    }

    @GetMapping("/sightings/{id}/photos/{photoId}/tile")
    ResponseEntity<Resource> photoTile(@PathVariable(required = false) SightingId id, @PathVariable(required = false) SightingPhotoId photoId,
                                       HttpServletRequest request) {
        return servePhoto(id, photoId, ImageVariant.TILE, request);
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
            logCommand.photos().remove(me.get(), photoId);
            return "redirect:/log/sightings/" + NamedValues.value(id);
        } catch (EntryNotFoundException none) {
            return notFound(response);
        }
    }

    // ---- watches -------------------------------------------------------------------------------------------

    @GetMapping("/watches/new")
    String newWatch(HttpServletRequest request, Model model) {
        Optional<NaturalistName> me = currentNaturalist(request);
        if (observer.state("newWatch", i -> i.isPresent(me, "signedIn")).observe(Level.INFO).isNotValid()) {
            return LOGIN;
        }
        model.addAttribute("form", new LogViews.WatchForm("/log/watches/new", "Log a watch", "/log",
                FIELD.format(ZonedDateTime.now(LogSettings.GARDEN)), "10", new LogViews.ParticipantRow("", "", "", ""),
                List.of(), places("", ""), "", kinds(), List.of()));
        chrome(model, request);
        return "ecology/watchForm";
    }

    @PostMapping("/watches/new")
    String recordWatch(@RequestParam MultiValueMap<String, String> form, HttpServletRequest request,
                       HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("recordWatch");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        LogForms.Parsed<LogForms.WatchInput> parsed = LogForms.watch(form, this::refOf);
        if (formRefused(methodObserver, parsed.errors())) {
            return watchFormAgain(form, parsed.errors(), "/log/watches/new", "Log a watch", "/log", request, response,
                    model);
        }
        LogForms.WatchInput input = parsed.value();
        try {
            WatchId id = logCommand.watches().record(me.get(), input.target(), input.startedOn(), input.duration(),
                    input.found(), input.zone(), input.subZone(), input.notes());
            return "redirect:/log/watches/" + NamedValues.value(id);
        } catch (UnknownParticipantException unknown) {
            return watchFormAgain(form, List.of("An organism in the watch is not in the catalogue."),
                    "/log/watches/new", "Log a watch", "/log", request, response, model);
        } catch (UnknownZoneException unknown) {
            return watchFormAgain(form, List.of("That zone, or sub-zone, is not one the garden has."),
                    "/log/watches/new", "Log a watch", "/log", request, response, model);
        } catch (InvariantViolationException refused) {
            return watchFormAgain(form, List.of(GENERIC_REFUSAL), "/log/watches/new", "Log a watch", "/log", request,
                    response, model);
        }
    }

    @GetMapping("/watches/{id}")
    String watch(@PathVariable(required = false) WatchId id, HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("watch");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Watch> found = logQuery.watches().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Watch watch = found.get();
        if (unusable(methodObserver, watch, "watch")) {
            return notFound(response);
        }
        List<LogViews.ParticipantLine> found2 = watch.found().stream()
                .map(each -> new LogViews.ParticipantLine(pretty(each.subject()) + " " + each.kind().label(),
                        each.count().toString(), "", patternHref(each.subject())))
                .toList();
        List<LogViews.Link> stories = logQuery.stories().forWatch(id).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "story")))
                .map(story -> new LogViews.Link(story.title(), "/log/stories/" + NamedValues.value(story.id())))
                .toList();
        model.addAttribute("watch", new LogViews.WatchPage(NamedValues.value(id).toString(), when(watch.startedOn()),
                minutes(watch.duration()), participantLine(watch.target()), found2,
                place(watch.zone() == null ? null : NamedValues.value(watch.zone()),
                        watch.subZone() == null ? null : NamedValues.value(watch.subZone())),
                watch.notes(), conditionsBox(methodObserver, conditionsOf(null, watch).of(id)), stories));
        chrome(model, request);
        return "ecology/watch";
    }

    @GetMapping("/watches/{id}/edit")
    String editWatchForm(@PathVariable(required = false) WatchId id, HttpServletRequest request, HttpServletResponse response,
                         Model model) {
        MethodObserver methodObserver = observer.forMethod("editWatchForm");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        Optional<Watch> found = logQuery.watches().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Watch watch = found.get();
        if (unusable(methodObserver, watch, "watch")) {
            return notFound(response);
        }
        List<LogViews.FoundRow> foundRows = watch.found().stream()
                .map(each -> new LogViews.FoundRow(encode(each.subject()), pretty(each.subject()),
                        each.kind().name(), each.count().toString()))
                .toList();
        model.addAttribute("form", new LogViews.WatchForm("/log/watches/" + NamedValues.value(id) + "/edit",
                "Edit this watch", "/log/watches/" + NamedValues.value(id),
                FIELD.format(watch.startedOn().atZone(LogSettings.GARDEN)), Long.toString(watch.duration().toMinutes()),
                new LogViews.ParticipantRow(encode(watch.target().subject()), pretty(watch.target().subject()), "", ""),
                foundRows, places(watch.zone() == null ? "" : NamedValues.value(watch.zone()),
                watch.subZone() == null ? "" : NamedValues.value(watch.subZone())),
                watch.notes() == null ? "" : watch.notes(), kinds(), List.of()));
        chrome(model, request);
        return "ecology/watchForm";
    }

    @PostMapping("/watches/{id}/edit")
    String correctWatch(@PathVariable(required = false) WatchId id, @RequestParam MultiValueMap<String, String> form,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("correctWatch");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String action = "/log/watches/" + NamedValues.value(id) + "/edit";
        String cancel = "/log/watches/" + NamedValues.value(id);
        LogForms.Parsed<LogForms.WatchInput> parsed = LogForms.watch(form, this::refOf);
        if (formRefused(methodObserver, parsed.errors())) {
            return watchFormAgain(form, parsed.errors(), action, "Edit this watch", cancel, request, response, model);
        }
        LogForms.WatchInput input = parsed.value();
        try {
            logCommand.watches().correct(me.get(), id, stored -> stored
                    .withTarget(input.target())
                    .withStartedOn(input.startedOn())
                    .withDuration(input.duration())
                    .withFound(input.found())
                    .withZone(input.zone())
                    .withSubZone(input.subZone())
                    .withNotes(input.notes()));
            return "redirect:" + cancel;
        } catch (EntryNotFoundException none) {
            return notFound(response);
        } catch (UnknownParticipantException unknown) {
            return watchFormAgain(form, List.of("An organism in the watch is not in the catalogue."), action,
                    "Edit this watch", cancel, request, response, model);
        } catch (UnknownZoneException unknown) {
            return watchFormAgain(form, List.of("That zone, or sub-zone, is not one the garden has."), action,
                    "Edit this watch", cancel, request, response, model);
        } catch (InvariantViolationException refused) {
            return watchFormAgain(form, List.of(GENERIC_REFUSAL), action, "Edit this watch", cancel, request,
                    response, model);
        }
    }

    @PostMapping("/watches/{id}/delete")
    String deleteWatch(@PathVariable(required = false) WatchId id, HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("deleteWatch");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        try {
            logCommand.watches().delete(me.get(), id);
            return "redirect:/log";
        } catch (EntryNotFoundException none) {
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
        model.addAttribute("form", storyForm(me.get(), "/log/stories/new", "Write a story", "/log", "", "",
                Set.of(), Set.of(), List.of()));
        chrome(model, request);
        return "ecology/storyForm";
    }

    @PostMapping("/stories/new")
    String writeStory(@RequestParam MultiValueMap<String, String> form, HttpServletRequest request,
                      HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("writeStory");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        LogForms.Parsed<LogForms.StoryInput> parsed = LogForms.story(form);
        if (formRefused(methodObserver, parsed.errors())) {
            return storyFormAgain(me.get(), form, parsed.errors(), "/log/stories/new", "Write a story", "/log",
                    request, response, model);
        }
        LogForms.StoryInput input = parsed.value();
        try {
            StoryId id = logCommand.stories().write(me.get(), input.title(), input.body(), input.sightings(),
                    input.watches());
            return "redirect:/log/stories/" + NamedValues.value(id);
        } catch (EntryNotFoundException unlinked) {
            // a linked entry is missing or not theirs (counted where it was thrown): one answer, in words
            return storyFormAgain(me.get(), form, List.of("A linked sighting or watch is not in your log."),
                    "/log/stories/new", "Write a story", "/log", request, response, model);
        } catch (InvariantViolationException refused) {
            return storyFormAgain(me.get(), form, List.of(GENERIC_REFUSAL), "/log/stories/new", "Write a story",
                    "/log", request, response, model);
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
        Optional<Story> found = logQuery.stories().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Story story = found.get();
        if (unusable(methodObserver, story, "story")) {
            return notFound(response);
        }
        // the story's own links, read by id in one select each: an old link is labelled as well as a new one
        Map<SightingId, Sighting> sightings = new HashMap<>();
        logQuery.sightings().forNaturalistAndIds(me.get(), Set.copyOf(story.sightings())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> sightings.put(each.id(), each));
        Map<WatchId, Watch> watches = new HashMap<>();
        logQuery.watches().forNaturalistAndIds(me.get(), Set.copyOf(story.watches())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "watch")))
                .forEach(each -> watches.put(each.id(), each));
        List<LogViews.Link> sightingLinks = story.sightings().stream()
                .map(each -> new LogViews.Link(sightings.containsKey(each) ? sightingTitle(sightings.get(each))
                        : "A sighting that is no longer in your log", "/log/sightings/" + NamedValues.value(each)))
                .toList();
        List<LogViews.Link> watchLinks = story.watches().stream()
                .map(each -> new LogViews.Link(watches.containsKey(each) ? watchTitle(watches.get(each))
                        : "A watch that is no longer in your log", "/log/watches/" + NamedValues.value(each)))
                .toList();
        model.addAttribute("story", new LogViews.StoryPage(NamedValues.value(id).toString(), story.title(),
                DAY.format(story.writtenOn().atZone(LogSettings.GARDEN)), story.body(), sightingLinks, watchLinks));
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
        Optional<Story> found = logQuery.stories().forNaturalistAndId(me.get(), id);
        if (found.isEmpty()) {
            return notFound(response);
        }
        Story story = found.get();
        if (unusable(methodObserver, story, "story")) {
            return notFound(response);
        }
        model.addAttribute("form", storyForm(me.get(), "/log/stories/" + NamedValues.value(id) + "/edit",
                "Edit this story", "/log/stories/" + NamedValues.value(id), story.title(), story.body(),
                Set.copyOf(story.sightings()), Set.copyOf(story.watches()), List.of()));
        chrome(model, request);
        return "ecology/storyForm";
    }

    @PostMapping("/stories/{id}/edit")
    String reviseStory(@PathVariable(required = false) StoryId id, @RequestParam MultiValueMap<String, String> form,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("reviseStory");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, id, "id")) {
            return notFound(response);
        }
        String action = "/log/stories/" + NamedValues.value(id) + "/edit";
        String cancel = "/log/stories/" + NamedValues.value(id);
        LogForms.Parsed<LogForms.StoryInput> parsed = LogForms.story(form);
        if (formRefused(methodObserver, parsed.errors())) {
            return storyFormAgain(me.get(), form, parsed.errors(), action, "Edit this story", cancel, request,
                    response, model);
        }
        LogForms.StoryInput input = parsed.value();
        try {
            logCommand.stories().revise(me.get(), id, stored -> stored
                    .withTitle(input.title())
                    .withBody(input.body())
                    .withSightings(input.sightings())
                    .withWatches(input.watches()));
            return "redirect:" + cancel;
        } catch (EntryNotFoundException none) {
            // the story is not theirs, or a link was tampered with to an entry that is not theirs: one answer,
            // counted where it was thrown
            return notFound(response);
        } catch (InvariantViolationException refused) {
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
            logCommand.stories().delete(me.get(), id);
            return "redirect:/log";
        } catch (EntryNotFoundException none) {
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
        methodObserver.arguments(i -> i
                .notBlank(subject, "subject")
                .whenNotNull(kind, c -> c.notBlank(kind, "kind"))
                .whenNotNull(object, c -> c.notBlank(object, "object")))
                .observe(Level.INFO);
        EntityRef subjectRef = subject == null ? null : refOf(subject);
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
            model.addAttribute("pattern", new LogViews.PatternPage(title, false, 0, "", "", List.of(), List.of(),
                    List.of(), List.of(), !between));
            chrome(model, request);
            return "ecology/pattern";
        }
        // the entries behind the counts, read by id in one select per kind and labelled like the rest of the log
        Map<SightingId, Sighting> sightings = new HashMap<>();
        logQuery.sightings().forNaturalistAndIds(me.get(), Set.copyOf(pattern.sightings()))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> sightings.put(each.id(), each));
        Map<WatchId, Watch> watches = new HashMap<>();
        logQuery.watches().forNaturalistAndIds(me.get(), Set.copyOf(pattern.watches()))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "watch")))
                .forEach(each -> watches.put(each.id(), each));
        List<LogViews.Link> entries = new ArrayList<>();
        sightings.values().stream().sorted(Comparator.comparing(Sighting::observedOn).reversed())
                .forEach(each -> entries.add(new LogViews.Link(sightingTitle(each),
                        "/log/sightings/" + NamedValues.value(each.id()))));
        List<Dated> datedWatches = watches.values().stream()
                .map(each -> new Dated(each.startedOn(), NamedValues.value(each.id()), new LogViews.Row("Watch", "",
                        watchTitle(each), "", "/log/watches/" + NamedValues.value(each.id()))))
                .toList();
        // sightings and watches in one list, newest first
        List<Dated> all = new ArrayList<>(datedWatches);
        sightings.values().forEach(each -> all.add(new Dated(each.observedOn(), NamedValues.value(each.id()),
                new LogViews.Row("Sighting", "", sightingTitle(each), "",
                        "/log/sightings/" + NamedValues.value(each.id())))));
        all.sort(NEWEST_FIRST);
        List<LogViews.Link> behind = all.stream()
                .map(each -> new LogViews.Link(each.row().title(), each.row().href()))
                .toList();
        model.addAttribute("pattern", new LogViews.PatternPage(title, pattern.enough(),
                pattern.sightings().size() + pattern.watches().size(), day(pattern.firstSeen()),
                day(pattern.lastSeen()), groupLines(pattern.sightingsBySoil(), sightings),
                groupLines(pattern.sightingsBySoilTemperature(), sightings),
                rateLines(pattern.watchRatesBySoil(), watches), behind, !between));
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
    ResponseEntity<List<LogViews.ParticipantChoice>> participants(
            @RequestParam(name = "q", required = false) String q, HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("participants");
        if (signedIn(methodObserver, request).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore()).build();
        }
        if (q == null || q.isBlank()) {
            return json(List.of());
        }
        // a search term is a few words: a longer one is cut, not searched
        String term = q.strip();
        if (term.length() > PICKER_QUERY_LIMIT) {
            term = term.substring(0, PICKER_QUERY_LIMIT);
        }
        Set<String> offered = new HashSet<>();
        List<LogViews.ParticipantChoice> choices = catalog.search(term).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.valueObject(e, "hit")))
                .map(this::choiceOf)
                .flatMap(Optional::stream)
                .filter(choice -> offered.add(choice.value()))
                .limit(PICKER_LIMIT)
                .toList();
        return json(choices);
    }

    /** The picker's offer for a hit, when it is an organism the log can name. */
    private Optional<LogViews.ParticipantChoice> choiceOf(SearchHit hit) {
        EntityRef ref = hit.target();
        // a domain the log cannot store a participant from is left out, not an error
        if (!(ref.name() instanceof RankName) || !codec.supports(ref)) {
            return Optional.empty();
        }
        String value = encode(ref);
        if (value == null) {
            return Optional.empty();
        }
        String rank = LogForms.labelOf(value.substring(0, value.lastIndexOf(LogForms.SEPARATOR)));
        return Optional.of(new LogViews.ParticipantChoice(ref.domain().value(), rank, ref.displayLabel(),
                pretty(ref) + " (" + rank.toLowerCase(Locale.ENGLISH) + ", " + ref.domain().value() + ")", value));
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static final String LOGIN = "redirect:/login";

    private static Optional<NaturalistName> currentNaturalist(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank() ? Optional.of(NaturalistName.of(s)) : Optional.empty();
    }

    /** The signed-in naturalist; an anonymous request is counted at INFO and sent to the login page. */
    private static Optional<NaturalistName> signedIn(MethodObserver methodObserver, HttpServletRequest request) {
        Optional<NaturalistName> me = currentNaturalist(request);
        methodObserver.state(i -> i
                .isPresent(me, "signedIn"))
                .observe(Level.INFO);
        return me;
    }

    /** Whether an id from the URL cannot be one: counted at INFO, and the caller answers not found (B1). */
    private static boolean unreadable(MethodObserver methodObserver, EntityId id, String label) {
        return methodObserver.arguments(i -> i.entityId(id, label)).observe(Level.INFO).isNotValid();
    }

    /** Whether a stored entry is not well formed enough to show: counted at WARN, and the caller answers not found. */
    private static boolean unusable(MethodObserver methodObserver, Named<?> entry, String label) {
        return methodObserver.state(i -> i.namedEntity(entry, label)).observe(Level.WARN).isNotValid();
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

    private static ResponseEntity<List<LogViews.ParticipantChoice>> json(List<LogViews.ParticipantChoice> body) {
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
            return ref.domain().value() + LogForms.SEPARATOR + codec.rankOf(ref) + LogForms.SEPARATOR
                    + ref.displayLabel();
        } catch (InvariantViolationException unowned) {
            // no registered domain owns the reference (counted there): it shows by name, without a pattern link
            observer.noticeError("encode", "rankOf", unowned, Handling.SWALLOWED);
            return null;
        }
    }

    private @Nullable String patternHref(EntityRef ref) {
        String encoded = encode(ref);
        return encoded == null ? null : "/log/patterns?subject=" + URLEncoder.encode(encoded, StandardCharsets.UTF_8);
    }

    private static String pretty(EntityRef ref) {
        return ref.displayLabel().replace('-', ' ');
    }

    private LogViews.ParticipantLine participantLine(Participant participant) {
        return new LogViews.ParticipantLine(pretty(participant.subject()),
                participant.count() == null ? "" : participant.count().toString(),
                participant.stage() == null ? "" : participant.stage(), patternHref(participant.subject()));
    }

    private static List<LogViews.KindChoice> kinds() {
        return Arrays.stream(InteractionKind.values())
                .map(kind -> new LogViews.KindChoice(kind.name(), kind.label()))
                .toList();
    }

    private static @Nullable InteractionKind kindOf(@Nullable String name) {
        return Arrays.stream(InteractionKind.values()).filter(kind -> kind.name().equals(name)).findFirst()
                .orElse(null);
    }

    private static String when(Instant instant) {
        return WHEN.format(instant.atZone(LogSettings.GARDEN));
    }

    private static String day(@Nullable LocalDate date) {
        return date == null ? "" : DAY.format(date);
    }

    private static String minutes(Duration duration) {
        long minutes = duration.toMinutes();
        return minutes >= 60 && minutes % 60 == 0 ? (minutes / 60) + (minutes == 60 ? " hour" : " hours")
                : minutes + (minutes == 1 ? " minute" : " minutes");
    }

    private static String place(@Nullable String zone, @Nullable String subZone) {
        if (zone == null) {
            return "";
        }
        return subZone == null ? zone : zone + ", " + subZone;
    }

    private static String errorText(@Nullable String error) {
        return switch (error == null ? "" : error) {
            case "image" -> "That photo could not be read, so it was not added.";
            case "busy" -> "The photo store is busy. Wait a moment and try again.";
            default -> "";
        };
    }

    // ---- rows ----------------------------------------------------------------------------------------------

    private LogViews.Row row(Sighting sighting) {
        String detail = sighting.interactions().isEmpty() ? place(
                sighting.zone() == null ? null : NamedValues.value(sighting.zone()),
                sighting.subZone() == null ? null : NamedValues.value(sighting.subZone()))
                : sighting.interactions().stream().map(this::sentence).findFirst().orElse("");
        return new LogViews.Row("Sighting", when(sighting.observedOn()), sightingTitle(sighting), detail,
                "/log/sightings/" + NamedValues.value(sighting.id()));
    }

    private LogViews.Row row(Watch watch) {
        String detail = watch.found().isEmpty() ? "Nothing came." : watch.found().stream()
                .map(each -> pretty(each.subject()) + " " + each.kind().label() + " (" + each.count() + ")")
                .reduce((a, b) -> a + ", " + b).orElse("");
        return new LogViews.Row("Watch", when(watch.startedOn()), watchTitle(watch), detail,
                "/log/watches/" + NamedValues.value(watch.id()));
    }

    private LogViews.Row row(Story story) {
        String body = story.body();
        return new LogViews.Row("Story", DAY.format(story.writtenOn().atZone(LogSettings.GARDEN)), story.title(),
                body.length() > 140 ? body.substring(0, 140) + "…" : body,
                "/log/stories/" + NamedValues.value(story.id()));
    }

    private static String sightingTitle(Sighting sighting) {
        return sighting.participants().stream().map(each -> pretty(each.subject()))
                .reduce((a, b) -> a + ", " + b).orElse("A sighting") + " · " + when(sighting.observedOn());
    }

    private static String watchTitle(Watch watch) {
        return "Watched " + pretty(watch.target().subject()) + " for " + minutes(watch.duration()) + " · "
                + when(watch.startedOn());
    }

    private String sentence(Interaction interaction) {
        return pretty(interaction.subject()) + " " + interaction.kind().label() + " " + pretty(interaction.object());
    }

    // ---- conditions ----------------------------------------------------------------------------------------

    /**
     * The conditions of one entry, looked up when it is read. A failed lookup is counted and the entry reads as
     * having none: the page still shows.
     */
    private LogConditions conditionsOf(@Nullable Sighting sighting, @Nullable Watch watch) {
        try {
            return conditionQuery.forEntries(sighting == null ? List.of() : List.of(sighting),
                    watch == null ? List.of() : List.of(watch));
        } catch (RuntimeException unavailable) {
            // a read page never throws: the entry reads without conditions
            observer.noticeError("conditionsOf", "conditionLookup", unavailable, Handling.SWALLOWED);
            return new LogConditions(Map.of(), Map.of());
        }
    }

    /** The conditions box of a page; an invalid soil reading is counted and the box reads without it. */
    private static LogViews.ConditionsBox conditionsBox(MethodObserver methodObserver, Conditions conditions) {
        String soil = conditions.soilProfile() == null ? null : NamedValues.value(conditions.soilProfile());
        Conditions.SoilReading reading = conditions.soilTemperature();
        if (reading == null || methodObserver.state(s -> s.valueObjectOrNull(reading, "soilTemperature"))
                .observe(Level.WARN).isNotValid()) {
            return new LogViews.ConditionsBox(soil, null, null, null);
        }
        String depth = NamedValues.value(reading.depth()).stripTrailingZeros().toPlainString();
        return new LogViews.ConditionsBox(soil, "soil temperature at " + depth + " in",
                reading.celsius().stripTrailingZeros().toPlainString() + " °C",
                "read by " + NamedValues.value(reading.sensor()) + " at " + when(reading.recordedAt()));
    }

    // ---- photos --------------------------------------------------------------------------------------------

    private static LogViews.PhotoTile photoTile(SightingId sighting, SightingPhoto photo) {
        String base = "/log/sightings/" + NamedValues.value(sighting) + "/photos/" + NamedValues.value(photo.id());
        return new LogViews.PhotoTile(base, base + "/tile", base + "/delete");
    }

    private String photoRefused(SightingId id, HttpServletResponse response, Model model,
                                HttpServletRequest request) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        model.addAttribute("back", "/log/sightings/" + NamedValues.value(id));
        chrome(model, request);
        return "ecology/photo-refused";
    }

    /**
     * Streams one variant of a photo of the viewer's own sighting. The photo is found through the owner-scoped
     * sighting read, so another naturalist's photo and a missing one are the same uncached 404.
     */
    private ResponseEntity<Resource> servePhoto(SightingId id, SightingPhotoId photoId, ImageVariant variant,
                                                HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("servePhoto");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore()).build();
        }
        if (methodObserver.arguments(i -> i
                .entityId(id, "id")
                .entityId(photoId, "photoId"))
                .observe(Level.INFO)
                .isNotValid()) {
            return photoNotFound();
        }
        if (logQuery.sightings().forNaturalistAndId(me.get(), id).isEmpty()) {
            return photoNotFound();
        }
        Optional<SightingPhoto> photo = logQuery.photos().forSightings(Set.of(id)).stream()
                .filter(each -> photoId.equals(each.id()))
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "photo")))
                .findFirst();
        if (methodObserver.state(i -> i
                .isPresent(photo, "photoFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return photoNotFound();
        }
        Optional<StoredImage> found;
        try {
            found = imageStore.read(LogSettings.IMAGE_SPACE, photo.get().resourceName(), variant);
        } catch (BulkheadFullException busy) {
            // the store's read cap is full: the browser retries this one photo
            methodObserver.refused("notBusy")
                    .observe(Level.WARN);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "1")
                    .cacheControl(CacheControl.noStore())
                    .build();
        }
        if (methodObserver.state(i -> i
                .isPresent(found, "fileFound"))
                .observe(Level.WARN)
                .isNotValid()) {
            return photoNotFound();
        }
        StoredImage stored = found.get();
        if (methodObserver.state(i -> i
                .valueObject(stored, "stored"))
                .observe(Level.WARN)
                .isNotValid()) {
            return photoNotFound();
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(stored.mediaType());
        } catch (InvalidMediaTypeException unparsable) {
            methodObserver.noticeError("mediaTypeParse", unparsable, Handling.SWALLOWED);
            return photoNotFound();
        }
        // private to the naturalist: never cached by a shared cache, and revalidated, since a removed photo must go
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(stored.size())
                .cacheControl(CacheControl.noCache().cachePrivate())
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

    private static ResponseEntity<Resource> photoNotFound() {
        return ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build();
    }

    // ---- forms, shown again --------------------------------------------------------------------------------

    private String sightingFormAgain(MultiValueMap<String, String> form, List<String> errors, String action,
                                     String heading, String cancel, HttpServletRequest request,
                                     HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        List<String> refs = LogForms.all(form, "participantRef");
        List<String> counts = LogForms.all(form, "participantCount");
        List<String> stages = LogForms.all(form, "participantStage");
        List<LogViews.ParticipantRow> participants = new ArrayList<>();
        for (int row = 0; row < refs.size(); row++) {
            if (!refs.get(row).isBlank()) {
                participants.add(new LogViews.ParticipantRow(refs.get(row), LogForms.labelOf(refs.get(row))
                        .replace('-', ' '), at(counts, row), at(stages, row)));
            }
        }
        List<String> subjects = LogForms.all(form, "interactionSubject");
        List<String> kinds = LogForms.all(form, "interactionKind");
        List<String> objects = LogForms.all(form, "interactionObject");
        List<LogViews.InteractionRow> interactions = new ArrayList<>();
        for (int row = 0; row < subjects.size(); row++) {
            interactions.add(new LogViews.InteractionRow(subjects.get(row), at(kinds, row), at(objects, row)));
        }
        model.addAttribute("form", new LogViews.SightingForm(action, heading, cancel,
                LogForms.first(form, "observedOn"), participants, interactions,
                places(LogForms.first(form, "zone"), LogForms.first(form, "subZone")),
                LogForms.first(form, "notes"), kinds(), errors));
        chrome(model, request);
        return "ecology/sightingForm";
    }

    private String watchFormAgain(MultiValueMap<String, String> form, List<String> errors, String action,
                                  String heading, String cancel, HttpServletRequest request,
                                  HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        String target = LogForms.first(form, "targetRef");
        List<String> refs = LogForms.all(form, "foundRef");
        List<String> kinds = LogForms.all(form, "foundKind");
        List<String> counts = LogForms.all(form, "foundCount");
        List<LogViews.FoundRow> found = new ArrayList<>();
        for (int row = 0; row < refs.size(); row++) {
            if (!refs.get(row).isBlank()) {
                found.add(new LogViews.FoundRow(refs.get(row), LogForms.labelOf(refs.get(row)).replace('-', ' '),
                        at(kinds, row), at(counts, row)));
            }
        }
        model.addAttribute("form", new LogViews.WatchForm(action, heading, cancel, LogForms.first(form, "startedOn"),
                LogForms.first(form, "minutes"),
                new LogViews.ParticipantRow(target, LogForms.labelOf(target).replace('-', ' '), "", ""), found,
                places(LogForms.first(form, "zone"), LogForms.first(form, "subZone")),
                LogForms.first(form, "notes"), kinds(), errors));
        chrome(model, request);
        return "ecology/watchForm";
    }

    private String storyFormAgain(NaturalistName me, MultiValueMap<String, String> form, List<String> errors,
                                  String action, String heading, String cancel, HttpServletRequest request,
                                  HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        model.addAttribute("form", storyForm(me, action, heading, cancel, LogForms.first(form, "title"),
                LogForms.first(form, "body"), LogForms.readableSightingIds(form), LogForms.readableWatchIds(form),
                errors));
        chrome(model, request);
        return "ecology/storyForm";
    }

    /**
     * The story form with the naturalist's recent entries to link, and every entry already linked even when it
     * is older than the page, labelled like the rest (read by id, one select each), so saving never drops a link
     * the naturalist did not remove.
     */
    private LogViews.StoryForm storyForm(NaturalistName me, String action, String heading, String cancel,
                                         String title, String body, Set<SightingId> linkedSightings,
                                         Set<WatchId> linkedWatches, List<String> errors) {
        MethodObserver methodObserver = observer.forMethod("storyForm");
        Map<SightingId, Sighting> sightings = new LinkedHashMap<>();
        logQuery.sightings().forNaturalist(me, PageRequest.console(0)).content().stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> sightings.put(each.id(), each));
        logQuery.sightings().forNaturalistAndIds(me, linkedSightings).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(each -> sightings.putIfAbsent(each.id(), each));
        List<LogViews.LinkChoice> sightingChoices = sightings.values().stream()
                .map(each -> new LogViews.LinkChoice(NamedValues.value(each.id()).toString(), sightingTitle(each),
                        linkedSightings.contains(each.id())))
                .toList();
        Map<WatchId, Watch> watches = new LinkedHashMap<>();
        logQuery.watches().forNaturalist(me, PageRequest.console(0)).content().stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "watch")))
                .forEach(each -> watches.put(each.id(), each));
        logQuery.watches().forNaturalistAndIds(me, linkedWatches).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "watch")))
                .forEach(each -> watches.putIfAbsent(each.id(), each));
        List<LogViews.LinkChoice> watchChoices = watches.values().stream()
                .map(each -> new LogViews.LinkChoice(NamedValues.value(each.id()).toString(), watchTitle(each),
                        linkedWatches.contains(each.id())))
                .toList();
        return new LogViews.StoryForm(action, heading, cancel, title, body, sightingChoices, watchChoices, errors);
    }

    /**
     * The garden's zones and sub-zones for the form's two selects, read in one select each, with the chosen values
     * kept even when the garden no longer lists them. A failed read is counted and leaves the garden without
     * zones: the form still shows, and says so.
     */
    private LogViews.PlaceChoices places(String zone, String subZone) {
        MethodObserver methodObserver = observer.forMethod("places");
        List<ZoneInfo> zones;
        List<SubZone> subZones;
        try {
            zones = zoneQuery.info().all().stream()
                    .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "zone")))
                    .toList();
            Set<ZoneName> names = new HashSet<>();
            zones.forEach(each -> names.add(each.name()));
            subZones = names.isEmpty() ? List.of() : zoneQuery.subZones().forZones(names).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "subZone")))
                    .toList();
        } catch (RuntimeException unavailable) {
            // a form never throws on a failed read: it shows without zones
            methodObserver.noticeError("zoneLookup", unavailable, Handling.SWALLOWED);
            zones = List.of();
            subZones = List.of();
        }
        List<LogViews.Choice> zoneChoices = new ArrayList<>(zones.stream()
                .map(each -> new LogViews.Choice(NamedValues.value(each.name()), pretty(NamedValues.value(each.name()))))
                .sorted(Comparator.comparing(LogViews.Choice::label))
                .toList());
        List<LogViews.SubZoneChoice> subZoneChoices = new ArrayList<>(subZones.stream()
                .map(each -> new LogViews.SubZoneChoice(NamedValues.value(each.name()),
                        pretty(NamedValues.value(each.name())), pretty(NamedValues.value(each.parentZoneName()))))
                .sorted(Comparator.comparing(LogViews.SubZoneChoice::zone)
                        .thenComparing(LogViews.SubZoneChoice::label))
                .toList());
        if (!zone.isEmpty() && zoneChoices.stream().noneMatch(each -> each.value().equals(zone))) {
            zoneChoices.add(new LogViews.Choice(zone, pretty(zone) + " (not in your garden)"));
        }
        if (!subZone.isEmpty() && subZoneChoices.stream().noneMatch(each -> each.value().equals(subZone))) {
            subZoneChoices.add(new LogViews.SubZoneChoice(subZone, pretty(subZone) + " (not in your garden)", ""));
        }
        return new LogViews.PlaceChoices(!zoneChoices.isEmpty(), zone, subZone, zoneChoices, subZoneChoices);
    }

    private static String pretty(String slug) {
        return slug.replace('-', ' ');
    }

    private static String at(List<String> values, int row) {
        return row < values.size() ? values.get(row) : "";
    }

    // ---- patterns, worded ----------------------------------------------------------------------------------

    private static List<LogViews.GroupLine> groupLines(List<Pattern.Group> groups,
                                                       Map<SightingId, Sighting> sightings) {
        return groups.stream()
                .map(group -> new LogViews.GroupLine(group.label(), group.count(), group.entries().stream()
                        .filter(sightings::containsKey)
                        .map(each -> new LogViews.Link(sightingTitle(sightings.get(each)),
                                "/log/sightings/" + NamedValues.value(each)))
                        .toList()))
                .toList();
    }

    private static List<LogViews.RateLine> rateLines(List<Pattern.RateGroup> rates, Map<WatchId, Watch> watches) {
        return rates.stream()
                .map(rate -> new LogViews.RateLine(rate.label(), rate.perTenMinutes().toPlainString(),
                        minutes(rate.watched()), rate.entries().stream()
                                .filter(watches::containsKey)
                                .map(each -> new LogViews.Link(watchTitle(watches.get(each)),
                                        "/log/watches/" + NamedValues.value(each)))
                                .toList()))
                .toList();
    }
}
