package com.naturalist.photos.console;

import com.naturalist.ddd.EntityId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.photos.Visibility;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Serves every stored photo at {@code /photos/{id}} and its tile at {@code /photos/{id}/tile}: a public photo to
 * anyone, signed in or not, and a private one to its owner alone. Anyone else asking for a private photo gets the
 * same uncached {@code 404} as for a photo that does not exist, never a {@code 403}, so a private photo's existence
 * is not revealed; so does a malformed id and a row whose file is gone. The route is open in the app's security
 * ({@code GET /photos/**} permitAll): the check is {@link Photo#visibleTo}, here. The viewer is read from the
 * {@code naturalist.currentNaturalistName} request attribute, as the other consoles read it.
 */
@Controller
@RequestMapping("/photos")
public class PhotosController {

    private static final Observer observer = Observer.forClass(PhotosController.class);

    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    /**
     * How long any cache may keep an ownerless catalogue photo, unchecked: a year, immutable, as the organism consoles'
     * image routes served them. Only those: an ownerless photo can never be made private ({@code setVisibility} leaves
     * it public) and nothing releases one, while a naturalist's public photo can be made private again, so it is never
     * kept unchecked.
     */
    private static final long CATALOGUE_MAX_AGE_DAYS = 365;

    private final PhotoQuery photoQuery;
    private final ImageStore imageStore;

    PhotosController(PhotoQuery photoQuery, ImageStore imageStore) {
        Objects.requireNonNull(photoQuery, "photoQuery");
        Objects.requireNonNull(imageStore, "imageStore");
        this.photoQuery = photoQuery;
        this.imageStore = imageStore;
    }

    @GetMapping("/{id}")
    ResponseEntity<Resource> photo(@PathVariable(required = false) PhotoId id, HttpServletRequest request) {
        return serve(id, ImageVariant.PHOTO, request);
    }

    @GetMapping("/{id}/tile")
    ResponseEntity<Resource> tile(@PathVariable(required = false) PhotoId id, HttpServletRequest request) {
        return serve(id, ImageVariant.TILE, request);
    }

    /**
     * Streams one variant of a photo the viewer may see. A malformed id, a missing photo, a private photo of someone
     * else's and a missing file are the same uncached 404; a full read cap is a 503 the browser retries.
     */
    private ResponseEntity<Resource> serve(@Nullable PhotoId id, ImageVariant variant, HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("serve");
        if (unreadable(methodObserver, id)) {
            return notFound();
        }
        @Nullable NaturalistName viewer = currentNaturalist(request).orElse(null);
        Optional<Photo> photo = photoQuery.byId(id)
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "photo")));
        // someone else's private photo is answered as a photo that is not there: counted, never told apart
        if (methodObserver.state(i -> i
                .isTrue(photo.isPresent() && photo.get().visibleTo(viewer), "visibleToViewer"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound();
        }
        Optional<StoredImage> found;
        try {
            found = imageStore.read(PhotoSettings.IMAGE_SPACE, photo.get().file(), variant);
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
            return notFound();
        }
        StoredImage stored = found.get();
        if (methodObserver.state(i -> i
                .valueObject(stored, "stored"))
                .observe(Level.WARN)
                .isNotValid()) {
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
                .cacheControl(cacheControl(photo.get()))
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
     * An ownerless catalogue photo is public for good, so any cache may keep it for a year, immutable. A naturalist's public
     * photo may be kept by any cache but is revalidated every time, since unsharing its zone makes it private again
     * and a cached copy must not outlive that. A private one is kept only by its owner's browser, and revalidated, so
     * a released photo goes at once.
     */
    private static CacheControl cacheControl(Photo photo) {
        if (photo.visibility() == Visibility.PRIVATE) {
            return CacheControl.noCache().cachePrivate();
        }
        return photo.owner() == null
                ? CacheControl.maxAge(CATALOGUE_MAX_AGE_DAYS, TimeUnit.DAYS).cachePublic().immutable()
                : CacheControl.noCache().cachePublic();
    }

    /** An uncached 404: the same answer for every photo the viewer may not have, so none is told apart. */
    private static ResponseEntity<Resource> notFound() {
        return ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build();
    }

    /** Whether an id from the URL cannot be one: counted at INFO, and the caller answers not found. */
    private static boolean unreadable(MethodObserver methodObserver, @Nullable EntityId id) {
        return methodObserver.arguments(i -> i.entityId(id, "id")).observe(Level.INFO).isNotValid();
    }

    private static Optional<NaturalistName> currentNaturalist(HttpServletRequest request) {
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        return slug instanceof String s && !s.isBlank() ? Optional.of(NaturalistName.of(s)) : Optional.empty();
    }
}
