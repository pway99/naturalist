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
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.zone.NotZoneOwnerException;
import com.naturalist.zone.ZoneCommand;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneNameTakenException;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A naturalist's zones: the list of the zones they own and the zones shared with them, the add form, and a zone's page
 * with the owner's controls to rename it, change its type and share it.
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

    /** What an owner is called when the naturalists domain cannot give their handle: never their slug. */
    static final String UNKNOWN_OWNER = "Another naturalist";

    private final ZoneQuery zoneQuery;
    private final ZoneCommand zoneCommand;
    private final NaturalistQuery naturalistQuery;

    ZonesController(ZoneQuery zoneQuery, ZoneCommand zoneCommand, NaturalistQuery naturalistQuery) {
        Objects.requireNonNull(zoneQuery, "zoneQuery");
        Objects.requireNonNull(zoneCommand, "zoneCommand");
        Objects.requireNonNull(naturalistQuery, "naturalistQuery");
        this.zoneQuery = zoneQuery;
        this.zoneCommand = zoneCommand;
        this.naturalistQuery = naturalistQuery;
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
        model.addAttribute("form", new ZoneViews.NewForm("", "", next, List.of(), ZoneViews.typeChoices(null)));
        chrome(model, request);
        return "zone/new";
    }

    @PostMapping("/new")
    String add(@RequestParam(name = "name", required = false) @Nullable String name,
               @RequestParam(name = "type", required = false) @Nullable String type,
               @RequestParam(name = "then", required = false) @Nullable String then, HttpServletRequest request,
               HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("add");
        Optional<NaturalistName> me = signedIn(methodObserver, request);
        if (me.isEmpty()) {
            return LOGIN;
        }
        String next = thenOf(methodObserver, then);
        ZoneForms.Parsed<ZoneName> parsedName = ZoneForms.name(name);
        ZoneForms.Parsed<ZoneType> parsedType = ZoneForms.type(type);
        List<String> errors = Stream.concat(parsedName.errors().stream(), parsedType.errors().stream()).toList();
        if (formRefused(methodObserver, errors)) {
            return newFormAgain(name, parsedType.value(), next, errors, request, response, model);
        }
        ZoneId added;
        try {
            added = zoneCommand.add(me.get(), parsedName.value(), parsedType.value());
        } catch (ZoneNameTakenException taken) {
            // counted where it was thrown
            return newFormAgain(name, parsedType.value(), next, List.of(ZoneForms.NAME_TAKEN_REFUSAL), request,
                    response, model);
        } catch (InvariantViolationException refused) {
            // counted where it was thrown
            return newFormAgain(name, parsedType.value(), next, List.of(ZoneForms.GENERIC_REFUSAL), request, response,
                    model);
        }
        String id = zoneText(added);
        return switch (next) {
            case ZoneForms.THEN_SIGHTING -> "redirect:/journal/sightings/new?zone=" + id;
            case ZoneForms.THEN_STAKEOUT -> "redirect:/journal/stakeouts/new?zone=" + id;
            default -> "redirect:/zones/" + id;
        };
    }

    private String newFormAgain(@Nullable String name, @Nullable ZoneType type, String then, List<String> errors,
                                HttpServletRequest request, HttpServletResponse response, Model model) {
        response.setStatus(UNPROCESSABLE);
        model.addAttribute("form", new ZoneViews.NewForm(name == null ? "" : name, type == null ? "" : type.name(),
                then, errors, ZoneViews.typeChoices(type)));
        chrome(model, request);
        return "zone/new";
    }

    // ---- a zone --------------------------------------------------------------------------------------------

    @GetMapping("/{zone}")
    String zonePage(@PathVariable(required = false) ZoneId zone, HttpServletRequest request,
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
        return page(methodObserver, found.get(), me.get(), null, List.of(), request, model);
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
        boolean owned = info.owner().equals(me);
        String owner = owned ? "" : handles(methodObserver, Set.of(info.owner()))
                .getOrDefault(info.owner(), UNKNOWN_OWNER);
        String nameField = typedName == null ? NamedValues.value(info.name()) : typedName;
        model.addAttribute("zone", new ZoneViews.ZonePage(zoneText(info.id()), NamedValues.value(info.name()),
                ZoneViews.typeLabel(info.type()), ZoneViews.sharingLabel(info.sharing()), owner, owned, nameField,
                ZoneViews.typeChoices(info.type()), ZoneViews.sharingChoices(info.sharing()), errors));
        chrome(model, request);
        return "zone/zone";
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
                .filter(info -> info.id().equals(zone))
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
