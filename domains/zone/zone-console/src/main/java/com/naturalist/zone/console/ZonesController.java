package com.naturalist.zone.console;

import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.Naturalist;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.naturalist.NaturalistQuery;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.zone.NotZoneOwnerException;
import com.naturalist.zone.ZoneCommand;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZonePhoto;
import com.naturalist.zone.ZonePhotoId;
import com.naturalist.zone.ZoneSettings;
import com.naturalist.zone.ZoneNameTakenException;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A naturalist's zones: the list of the zones they own and the zones other naturalists share with everyone, the add
 * form, and a zone's page with the owner's controls to rename it, change its type and share it, and its dated photo
 * gallery.
 *
 * <p>A zone the signed-in naturalist cannot see, a zone that does not exist and a malformed id are all answered by the
 * same {@code 404} page, and so is a change by someone who is not the owner: it names nothing, and no refusal's
 * constraint name is ever sent to the client. Owners are named by their public handle. Only the list degrades:
 * a failed lookup of the handles or of the zone list is counted and the page shows what it still can. A zone page or a
 * write whose read fails is an error: the consumer decides.
 */
@Controller
@RequestMapping("/zones")
public class ZonesController {

    private static final Observer observer = Observer.forClass(ZonesController.class);

    /** Written by the app's NaturalistHeaderInterceptor (same literal, by convention). */
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";
    private static final String CSRF_PARAM_ATTRIBUTE = "naturalistCsrfParam";
    private static final String CSRF_TOKEN_ATTRIBUTE = "naturalistCsrfToken";

    private static final String LOGIN = "redirect:/login";

    /** HTTP 422: the form was read and refused. */
    private static final int UNPROCESSABLE = 422;

    /** The most photos one upload takes. */
    static final int MAX_PHOTOS = 10;

    /** The garden's own time zone: "today" for a photo's date is today here, wherever the server runs. */
    private static final java.time.ZoneId GARDEN = java.time.ZoneId.of("America/Los_Angeles");

    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    /** What an owner is called when the naturalists domain cannot give their handle: never their slug. */
    static final String UNKNOWN_OWNER = "Another naturalist";

    static final String NO_PHOTOS_REFUSAL = "Choose at least one photo.";

    private final ZoneQuery zoneQuery;
    private final ZoneCommand zoneCommand;
    private final NaturalistQuery naturalistQuery;
    private final ImageStore imageStore;

    ZonesController(ZoneQuery zoneQuery, ZoneCommand zoneCommand, NaturalistQuery naturalistQuery,
                    ImageStore imageStore) {
        Objects.requireNonNull(zoneQuery, "zoneQuery");
        Objects.requireNonNull(zoneCommand, "zoneCommand");
        Objects.requireNonNull(naturalistQuery, "naturalistQuery");
        Objects.requireNonNull(imageStore, "imageStore");
        this.zoneQuery = zoneQuery;
        this.zoneCommand = zoneCommand;
        this.naturalistQuery = naturalistQuery;
        this.imageStore = imageStore;
    }

    // ---- the list ------------------------------------------------------------------------------------------

    @GetMapping
    String list(HttpServletRequest request, Model model) {
        MethodObserver methodObserver = observer.forMethod("list");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        List<ZoneInfo> visible = visibleZones(methodObserver, me.get());
        Map<NaturalistName, String> handles = handles(methodObserver, visible.stream()
                .map(ZoneInfo::owner)
                .filter(owner -> !owner.equals(me.get()))
                .collect(Collectors.toSet()));
        Comparator<ZoneInfo> byName = Comparator.comparing(info -> NamedValues.value(info.name()).toLowerCase());
        List<ZoneViews.Row> yours = visible.stream()
                .filter(info -> info.owner().equals(me.get()))
                .sorted(byName)
                .map(info -> row(info, ""))
                .toList();
        List<ZoneViews.Row> shared = visible.stream()
                .filter(info -> !info.owner().equals(me.get()))
                .sorted(byName)
                .map(info -> row(info, handles.getOrDefault(info.owner(), UNKNOWN_OWNER)))
                .toList();
        model.addAttribute("page", new ZoneViews.ListPage(yours, shared));
        chrome(model, request);
        return "zone/list";
    }

    // ---- add -----------------------------------------------------------------------------------------------

    @GetMapping("/new")
    String newZone(@RequestParam(name = "then", required = false) @Nullable String then, HttpServletRequest request,
                   Model model) {
        MethodObserver methodObserver = observer.forMethod("newZone");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        String next = thenOf(methodObserver, then);
        LocalDate today = today();
        model.addAttribute("form", new ZoneViews.NewForm("", "", next, List.of(), ZoneViews.typeChoices(null),
                today.toString(), today.toString()));
        chrome(model, request);
        return "zone/new";
    }

    @PostMapping("/new")
    String add(@RequestParam(name = "name", required = false) @Nullable String name,
               @RequestParam(name = "type", required = false) @Nullable String type,
               @RequestParam(name = "then", required = false) @Nullable String then,
               @RequestParam(name = "takenOn", required = false) @Nullable String takenOn,
               @RequestParam(name = "photos", required = false) @Nullable List<MultipartFile> photos,
               HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("add");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        String next = thenOf(methodObserver, then);
        // a file input with nothing chosen still posts one empty part
        List<MultipartFile> chosen = chosen(photos);
        ZoneForms.Parsed<ZoneName> parsedName = ZoneForms.name(name);
        ZoneForms.Parsed<ZoneType> parsedType = ZoneForms.type(type);
        LocalDate today = today();
        ZoneForms.Parsed<LocalDate> parsedTakenOn = ZoneForms.takenOn(takenOn, today);
        List<String> errors = new ArrayList<>();
        errors.addAll(parsedName.errors());
        errors.addAll(parsedType.errors());
        errors.addAll(parsedTakenOn.errors());
        errors.addAll(photoCountErrors(methodObserver, chosen));
        if (formRefused(methodObserver, errors)) {
            return newFormAgain(name, parsedType.value(), next, takenOn, today, withPhotoHint(errors, chosen), request,
                    response, model);
        }
        ZoneId added;
        try {
            added = zoneCommand.add(me.get(), parsedName.value(), parsedType.value());
        } catch (ZoneNameTakenException taken) {
            // counted where it was thrown
            return newFormAgain(name, parsedType.value(), next, takenOn, today,
                    withPhotoHint(List.of(ZoneForms.NAME_TAKEN_REFUSAL), chosen), request, response, model);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown
            return newFormAgain(name, parsedType.value(), next, takenOn, today,
                    withPhotoHint(List.of(ZoneForms.GENERIC_REFUSAL), chosen), request, response, model);
        }
        String id = zoneText(added);
        // the zone is kept whatever happens to its photos: each is read only now, after the form was accepted
        int stored;
        try {
            stored = storePhotos(methodObserver, me.get(), added, parsedTakenOn.value(), chosen);
        } catch (NotZoneOwnerException none) {
            // impossible straight after adding: counted here, and every photo is reported skipped
            methodObserver.noticeError("photosAddAll", none, Handling.SWALLOWED);
            stored = 0;
        }
        int skipped = chosen.size() - stored;
        if (skipped > 0) {
            // the naturalist is told on the zone's page, which is where the missing photos are added again; a known
            // `then` rides along so the page can offer the way on
            return skippedRedirect(added, skipped, chosen.size()) + (next.isEmpty() ? "" : "&then=" + next);
        }
        return switch (next) {
            case ZoneForms.THEN_SIGHTING -> "redirect:/journal/sightings/new?zone=" + id;
            case ZoneForms.THEN_STAKEOUT -> "redirect:/journal/stakeouts/new?zone=" + id;
            default -> "redirect:/zones/" + id;
        };
    }

    private String newFormAgain(@Nullable String name, @Nullable ZoneType type, String then, @Nullable String takenOn,
                                LocalDate today, List<String> errors, HttpServletRequest request,
                                HttpServletResponse response, Model model) {
        response.setStatus(UNPROCESSABLE);
        model.addAttribute("form", new ZoneViews.NewForm(name == null ? "" : name, type == null ? "" : type.name(),
                then, errors, ZoneViews.typeChoices(type), takenOn == null ? today.toString() : takenOn,
                today.toString()));
        chrome(model, request);
        return "zone/new";
    }

    // ---- a zone --------------------------------------------------------------------------------------------

    @GetMapping("/{zone}")
    String zonePage(@PathVariable(required = false) ZoneId zone,
                    @RequestParam(name = "skipped", required = false) @Nullable String skipped,
                    @RequestParam(name = "sent", required = false) @Nullable String sent,
                    @RequestParam(name = "then", required = false) @Nullable String then, HttpServletRequest request,
                    HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("zonePage");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        Optional<ZoneInfo> found = visibleZone(methodObserver, me.get(), zone);
        if (found.isEmpty()) {
            return notFound(response);
        }
        return page(methodObserver, found.get(), me.get(), null, List.of(), skippedNoteFor(methodObserver, skipped, sent),
                null, thenOf(methodObserver, then), request, model);
    }

    @PostMapping("/{zone}/name")
    String rename(@PathVariable(required = false) ZoneId zone,
                  @RequestParam(name = "name", required = false) @Nullable String name, HttpServletRequest request,
                  HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("rename");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        Optional<ZoneInfo> owned = ownedZone(methodObserver, me.get(), zone);
        if (owned.isEmpty()) {
            return notFound(response);
        }
        ZoneForms.Parsed<ZoneName> parsed = ZoneForms.name(name);
        if (formRefused(methodObserver, parsed.errors())) {
            return pageAgain(methodObserver, owned.get(), me.get(), name, parsed.errors(), request, response, model);
        }
        try {
            zoneCommand.rename(me.get(), zone, parsed.value());
        } catch (NotZoneOwnerException notOwner) {
            // counted where it was thrown
            return notFound(response);
        } catch (ZoneNameTakenException taken) {
            // counted where it was thrown
            return pageAgain(methodObserver, owned.get(), me.get(), name, List.of(ZoneForms.NAME_TAKEN_REFUSAL),
                    request, response, model);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown
            return pageAgain(methodObserver, owned.get(), me.get(), name, List.of(ZoneForms.GENERIC_REFUSAL), request,
                    response, model);
        }
        return back(zone);
    }

    @PostMapping("/{zone}/type")
    String retype(@PathVariable(required = false) ZoneId zone,
                  @RequestParam(name = "type", required = false) @Nullable String type, HttpServletRequest request,
                  HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("retype");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        Optional<ZoneInfo> owned = ownedZone(methodObserver, me.get(), zone);
        if (owned.isEmpty()) {
            return notFound(response);
        }
        ZoneForms.Parsed<ZoneType> parsed = ZoneForms.type(type);
        if (formRefused(methodObserver, parsed.errors())) {
            return pageAgain(methodObserver, owned.get(), me.get(), null, parsed.errors(), request, response, model);
        }
        try {
            zoneCommand.changeType(me.get(), zone, parsed.value());
        } catch (NotZoneOwnerException notOwner) {
            // counted where it was thrown
            return notFound(response);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown
            return pageAgain(methodObserver, owned.get(), me.get(), null, List.of(ZoneForms.GENERIC_REFUSAL), request,
                    response, model);
        }
        return back(zone);
    }

    @PostMapping("/{zone}/sharing")
    String share(@PathVariable(required = false) ZoneId zone,
                 @RequestParam(name = "sharing", required = false) @Nullable String sharing,
                 HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("share");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        Optional<ZoneInfo> owned = ownedZone(methodObserver, me.get(), zone);
        if (owned.isEmpty()) {
            return notFound(response);
        }
        ZoneForms.Parsed<ZoneSharing> parsed = ZoneForms.sharing(sharing);
        if (formRefused(methodObserver, parsed.errors())) {
            return pageAgain(methodObserver, owned.get(), me.get(), null, parsed.errors(), request, response, model);
        }
        try {
            zoneCommand.share(me.get(), zone, parsed.value());
        } catch (NotZoneOwnerException notOwner) {
            // counted where it was thrown
            return notFound(response);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown
            return pageAgain(methodObserver, owned.get(), me.get(), null, List.of(ZoneForms.GENERIC_REFUSAL), request,
                    response, model);
        }
        return back(zone);
    }

    // ---- the gallery ---------------------------------------------------------------------------------------

    @PostMapping("/{zone}/photos")
    String addPhotos(@PathVariable(required = false) ZoneId zone,
                     @RequestParam(name = "takenOn", required = false) @Nullable String takenOn,
                     @RequestParam(name = "photos", required = false) @Nullable List<MultipartFile> photos,
                     HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("addPhotos");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        Optional<ZoneInfo> owned = ownedZone(methodObserver, me.get(), zone);
        if (owned.isEmpty()) {
            return notFound(response);
        }
        List<MultipartFile> chosen = chosen(photos);
        ZoneForms.Parsed<LocalDate> parsedTakenOn = ZoneForms.takenOn(takenOn, today());
        List<String> errors = new ArrayList<>(parsedTakenOn.errors());
        errors.addAll(photoCountErrors(methodObserver, chosen));
        if (chosen.isEmpty()) {
            errors.add(NO_PHOTOS_REFUSAL);
        }
        if (formRefused(methodObserver, errors)) {
            response.setStatus(UNPROCESSABLE);
            return page(methodObserver, owned.get(), me.get(), null, withPhotoHint(errors, chosen), "", takenOn,
                    "", request, model);
        }
        int skipped;
        try {
            skipped = chosen.size() - storePhotos(methodObserver, me.get(), zone, parsedTakenOn.value(), chosen);
        } catch (NotZoneOwnerException notOwner) {
            // counted where it was thrown
            return notFound(response);
        }
        return skipped == 0 ? back(zone) : skippedRedirect(zone, skipped, chosen.size());
    }

    @GetMapping("/{zone}/photos/{photo}")
    ResponseEntity<Resource> photo(@PathVariable(required = false) ZoneId zone,
                                   @PathVariable(required = false) ZonePhotoId photo, HttpServletRequest request) {
        return servePhoto(zone, photo, ImageVariant.PHOTO, request);
    }

    @GetMapping("/{zone}/photos/{photo}/tile")
    ResponseEntity<Resource> photoTile(@PathVariable(required = false) ZoneId zone,
                                       @PathVariable(required = false) ZonePhotoId photo, HttpServletRequest request) {
        return servePhoto(zone, photo, ImageVariant.TILE, request);
    }

    @PostMapping("/{zone}/photos/{photo}/delete")
    String removePhoto(@PathVariable(required = false) ZoneId zone,
                       @PathVariable(required = false) ZonePhotoId photo, HttpServletRequest request,
                       HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("removePhoto");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        if (unreadable(methodObserver, photo, "photo")) {
            return notFound(response);
        }
        if (ownedZone(methodObserver, me.get(), zone).isEmpty()) {
            return notFound(response);
        }
        try {
            zoneCommand.photos().remove(me.get(), zone, photo);
        } catch (NotZoneOwnerException notOwner) {
            // counted where it was thrown: a photo of another zone is no photo of this one
            return notFound(response);
        }
        return back(zone);
    }

    /** The uploads the naturalist actually chose: a file input with nothing chosen still posts one empty part. */
    private static List<MultipartFile> chosen(@Nullable List<MultipartFile> photos) {
        return photos == null ? List.of() : photos.stream().filter(part -> !part.isEmpty()).toList();
    }

    /** The form error for too many photos, counted at INFO; empty when the count is within the cap. */
    private static List<String> photoCountErrors(MethodObserver methodObserver, List<MultipartFile> chosen) {
        boolean tooMany = methodObserver.state(i -> i
                .atMost(chosen.size(), MAX_PHOTOS, "photosWithinCap"))
                .observe(Level.INFO)
                .isNotValid();
        return tooMany ? List.of("Choose at most " + MAX_PHOTOS + " photos.") : List.of();
    }

    private static List<String> withPhotoHint(List<String> errors, List<MultipartFile> chosen) {
        if (chosen.isEmpty()) {
            return errors;
        }
        List<String> hinted = new ArrayList<>(errors);
        hinted.add("Choose the photos again.");
        return hinted;
    }

    /**
     * Reads each chosen photo and stores the usable ones in the zone as taken on {@code takenOn}.
     *
     * @return how many were stored; the caller reports the rest as skipped
     * @throws NotZoneOwnerException when the zone is missing or not the owner's; nothing is stored
     */
    private int storePhotos(MethodObserver methodObserver, NaturalistName me, ZoneId zone, LocalDate takenOn,
                            List<MultipartFile> chosen) {
        List<ImageUpload> usable = new ArrayList<>();
        for (MultipartFile photo : chosen) {
            ready(methodObserver, photo).ifPresent(usable::add);
        }
        if (usable.isEmpty()) {
            return 0;
        }
        return zoneCommand.photos().addAll(me, zone, takenOn, usable).size();
    }

    /** One uploaded photo checked and ready to store; empty (counted) when it is unreadable or not storable. */
    private Optional<ImageUpload> ready(MethodObserver methodObserver, MultipartFile imageFile) {
        byte[] bytes;
        try {
            bytes = imageFile.getBytes();
        } catch (IOException unreadable) {
            // the multipart body could not be read: nothing is stored, and the photo is reported skipped
            methodObserver.noticeError("multipartRead", unreadable, Handling.SWALLOWED);
            return Optional.empty();
        }
        ImageUpload upload = ImageUpload.of(bytes);
        if (methodObserver.state(i -> i
                .valueObject(upload, "upload"))
                .observe(Level.INFO)
                .isNotValid()) {
            // not a JPEG, PNG or WebP, or oversize: nothing is stored
            return Optional.empty();
        }
        try {
            imageStore.requireStorable(upload);
        } catch (InvariantViolationException unstorable) {
            // a valid format the store cannot use (undecodable, or a declared pixel bomb): counted by the store
            return Optional.empty();
        }
        return Optional.of(upload);
    }

    /**
     * Streams one variant of a photo of a zone the viewer can see. A malformed id, a zone the viewer cannot see and a
     * photo that is not in that zone are the same uncached 404; a full read cap is a 503 the browser retries.
     */
    private ResponseEntity<Resource> servePhoto(@Nullable ZoneId zone, @Nullable ZonePhotoId photoId,
                                                ImageVariant variant, HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("servePhoto");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore()).build();
        }
        if (unreadable(methodObserver, photoId, "photo")) {
            return photoNotFound();
        }
        if (visibleZone(methodObserver, me.get(), zone).isEmpty()) {
            return photoNotFound();
        }
        // one photo by its id: a photo of another zone is no photo of this one
        Optional<ZonePhoto> photo = zoneQuery.photos().getByName(photoId)
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "photo")))
                .filter(each -> zone.equals(each.zone()));
        if (methodObserver.state(i -> i
                .isPresent(photo, "photoFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return photoNotFound();
        }
        Optional<StoredImage> found;
        try {
            found = imageStore.read(ZoneSettings.IMAGE_SPACE, photo.get().resourceName(), variant);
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
        // private to the viewer: never cached by a shared cache, and revalidated, since a removed photo must go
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

    private static String skippedRedirect(ZoneId zone, int skipped, int sent) {
        return back(zone) + "?skipped=" + skipped + "&sent=" + sent;
    }

    /** The garden's today: the latest day a photo can be said to be taken. */
    private static LocalDate today() {
        return LocalDate.now(GARDEN);
    }

    // ---- pages ---------------------------------------------------------------------------------------------

    /** The zone's page again with what to fix, as a 422. */
    private String pageAgain(MethodObserver methodObserver, ZoneInfo info, NaturalistName me, @Nullable String typedName,
                             List<String> errors, HttpServletRequest request, HttpServletResponse response,
                             Model model) {
        response.setStatus(UNPROCESSABLE);
        return page(methodObserver, info, me, typedName, errors, request, model);
    }

    private String page(MethodObserver methodObserver, ZoneInfo info, NaturalistName me, @Nullable String typedName,
                        List<String> errors, HttpServletRequest request, Model model) {
        return page(methodObserver, info, me, typedName, errors, "", null, "", request, model);
    }

    private String page(MethodObserver methodObserver, ZoneInfo info, NaturalistName me, @Nullable String typedName,
                        List<String> errors, String note, @Nullable String typedTakenOn, String then,
                        HttpServletRequest request, Model model) {
        boolean owned = info.owner().equals(me);
        String owner = owned ? "" : handles(methodObserver, Set.of(info.owner()))
                .getOrDefault(info.owner(), UNKNOWN_OWNER);
        String nameField = typedName == null ? NamedValues.value(info.name()) : typedName;
        LocalDate today = today();
        String takenOn = typedTakenOn == null || typedTakenOn.isBlank() ? today.toString() : typedTakenOn;
        model.addAttribute("zone", new ZoneViews.ZonePage(zoneText(info.id()), NamedValues.value(info.name()),
                ZoneViews.typeLabel(info.type()), ZoneViews.sharingLabel(info.sharing()), owner, owned, nameField,
                ZoneViews.typeChoices(info.type()), ZoneViews.sharingChoices(info.sharing()), errors,
                gallery(methodObserver, info.id()), note, takenOn, today.toString(), nextLinks(info.id(), then)));
        chrome(model, request);
        return "zone/zone";
    }

    /** The link to carry on to, for a known {@code then}; none otherwise. */
    private static List<ZoneViews.Next> nextLinks(ZoneId zone, String then) {
        return switch (then) {
            case ZoneForms.THEN_SIGHTING -> List.of(new ZoneViews.Next(
                    "/journal/sightings/new?zone=" + zoneText(zone), "Record a sighting here"));
            case ZoneForms.THEN_STAKEOUT -> List.of(new ZoneViews.Next(
                    "/journal/stakeouts/new?zone=" + zoneText(zone), "Record a stakeout here"));
            default -> List.of();
        };
    }

    /**
     * The zone's photos grouped by the day they were taken, newest day first. A stored photo that is not well formed
     * is counted at WARN and left out. A failed read is an error: the page does not degrade.
     */
    private List<ZoneViews.Day> gallery(MethodObserver methodObserver, ZoneId zone) {
        String base = "/zones/" + zoneText(zone) + "/photos/";
        Map<LocalDate, List<ZoneViews.PhotoTile>> byDay = new LinkedHashMap<>();
        zoneQuery.photos().forZone(zone).stream()
                .filter(methodObserver.validState(Level.WARN, (i, photo) -> i
                        .namedEntity(photo, "photo")))
                .forEach(photo -> {
                    String href = base + NamedValues.value(photo.id());
                    byDay.computeIfAbsent(photo.takenOn(), day -> new ArrayList<>())
                            .add(new ZoneViews.PhotoTile(href, href + "/tile", href + "/delete"));
                });
        return byDay.entrySet().stream()
                .map(day -> new ZoneViews.Day(day.getKey().toString(), DAY_LABEL.format(day.getKey()), day.getValue()))
                .toList();
    }

    /**
     * The note for the photos skipped while adding, from the counts the redirect carried. The counts are the caller's
     * input: a pair that is not plain integers with {@code 0 < skipped <= sent} is counted at INFO and shows no
     * note. They stay strings so a tampered value is counted here instead of failing the page's binding.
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
        boolean outOfRange = methodObserver.state(i -> i
                .atLeast(skippedCount, 1, "skipped")
                .notNull(sentCount, "sent")
                .whenNotNull(sentCount, c -> c.atMost(skippedCount, sentCount, "skippedWithinSent")))
                .observe(Level.INFO)
                .isNotValid();
        return outOfRange ? "" : skippedCount + " of " + sentCount + " photos could not be added.";
    }

    /** Whether the text is a plain non-negative int: digits only, short enough to parse. */
    private static boolean isCount(String text) {
        return !text.isEmpty() && text.length() <= 9 && text.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    /** The one 404: the same page and the same body for a missing zone, another naturalist's and a malformed id. */
    private static String notFound(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        return "zone/not-found";
    }

    private static String back(ZoneId zone) {
        return "redirect:/zones/" + zoneText(zone);
    }

    // ---- reads ---------------------------------------------------------------------------------------------

    /**
     * Every zone the viewer can see. A failed read is counted and leaves the list empty; a stored zone that is not
     * well formed is counted at WARN and left out.
     */
    private List<ZoneInfo> visibleZones(MethodObserver methodObserver, NaturalistName me) {
        try {
            return zoneQuery.info().visibleTo(me).stream()
                    .filter(methodObserver.validState(Level.WARN, (i, info) -> i
                            .namedEntity(info, "zoneInfo")))
                    .toList();
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("zoneList", unavailable, Handling.SWALLOWED);
            return List.of();
        }
    }

    /**
     * The zone, when it is one the viewer can see; otherwise empty, counted at INFO and answered as not found (a zone
     * that is not well formed is counted at WARN and treated the same). It is found among the zones visible to the
     * viewer, so a zone they cannot see is indistinguishable from one that does not exist, and the read is a different
     * select from the one the command makes: one request, one read of each.
     */
    private Optional<ZoneInfo> visibleZone(MethodObserver methodObserver, NaturalistName me, @Nullable ZoneId zone) {
        if (unreadable(methodObserver, zone, "zone")) {
            return Optional.empty();
        }
        Optional<ZoneInfo> found = zoneQuery.info().visibleTo(me).stream()
                .filter(info -> zone.equals(info.id()))
                .findFirst();
        if (methodObserver.state(i -> i
                .isPresent(found, "zoneVisible"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        if (methodObserver.state(i -> i
                .namedEntity(found.get(), "zoneInfo"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        return found;
    }

    /** The zone, when the viewer can see it and owns it; a shared zone someone else owns is not theirs to change. */
    private Optional<ZoneInfo> ownedZone(MethodObserver methodObserver, NaturalistName me, @Nullable ZoneId zone) {
        Optional<ZoneInfo> visible = visibleZone(methodObserver, me, zone);
        if (visible.isEmpty()) {
            return Optional.empty();
        }
        boolean owns = visible.get().owner().equals(me);
        if (methodObserver.state(i -> i
                .isTrue(owns, "zoneOwned"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        return visible;
    }

    /**
     * The public handles of the given owners, in one read. A failed read is counted and leaves the map empty; an
     * owner the naturalists domain does not list is counted. The caller shows {@link #UNKNOWN_OWNER} for each missing
     * one, never the owner's slug.
     */
    private Map<NaturalistName, String> handles(MethodObserver methodObserver, Set<NaturalistName> owners) {
        if (owners.isEmpty()) {
            return Map.of();
        }
        try {
            Map<NaturalistName, String> handles = naturalistQuery.findByNameSet(new HashSet<>(owners)).stream()
                    .filter(methodObserver.validState(Level.WARN, (i, naturalist) -> i
                            .namedEntity(naturalist, "naturalist")))
                    .collect(Collectors.toMap(Naturalist::name, Naturalist::publicHandle));
            Predicate<NaturalistName> listed = methodObserver.validState(Level.WARN, (i, owner) -> i
                    .isTrue(handles.containsKey(owner), "ownerListed"));
            for (NaturalistName owner : owners) {
                listed.test(owner);
            }
            return handles;
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("ownerHandleLookup", unavailable, Handling.SWALLOWED);
            return Map.of();
        }
    }

    private static ZoneViews.Row row(ZoneInfo info, String owner) {
        return new ZoneViews.Row(zoneText(info.id()), NamedValues.value(info.name()),
                ZoneViews.typeLabel(info.type()), ZoneViews.sharingLabel(info.sharing()), owner);
    }

    // ---- helpers -------------------------------------------------------------------------------------------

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

    /** Whether an id from the URL cannot be one: counted at INFO, and the caller answers not found. */
    private static boolean unreadable(MethodObserver methodObserver, @Nullable EntityId id, String label) {
        return methodObserver.arguments(i -> i.entityId(id, label)).observe(Level.INFO).isNotValid();
    }

    /** Counts a form the naturalist must fix, at INFO; true when it has to be shown again. */
    private static boolean formRefused(MethodObserver methodObserver, List<String> errors) {
        return methodObserver.state(i -> i
                .isTrue(errors.isEmpty(), "formReadable"))
                .observe(Level.INFO)
                .isNotValid();
    }

    /** {@code then} when it is a known value; anything else is counted at INFO and ignored, so it is never followed. */
    private static String thenOf(MethodObserver methodObserver, @Nullable String then) {
        if (then != null && !then.isEmpty()) {
            methodObserver.arguments(i -> i
                    .isTrue(ZoneForms.knownThen(then), "thenKnown"))
                    .observe(Level.INFO);
        }
        return ZoneForms.thenOrEmpty(then);
    }

    /** A zone id as page text; the id is validated, which is why plain concatenation into a URL is safe. */
    private static String zoneText(ZoneId zone) {
        return NamedValues.value(zone).toString();
    }

    private static void chrome(Model model, HttpServletRequest request) {
        Object param = request.getAttribute(CSRF_PARAM_ATTRIBUTE);
        Object token = request.getAttribute(CSRF_TOKEN_ATTRIBUTE);
        model.addAttribute("csrfParam", param instanceof String s ? s : "");
        model.addAttribute("csrfToken", token instanceof String s ? s : "");
    }
}
