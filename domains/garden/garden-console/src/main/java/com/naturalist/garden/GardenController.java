package com.naturalist.garden;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZoneName;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Read-only viewer for what is growing in the garden: the planted zones, and what went into each.
 * <p>
 * Routes follow the model rather than a friendlier synonym. A URL is an addressable contract, not
 * page copy — {@code /garden/planted-zones/<zone id>/backyard-south} stays true when the heading
 * above it says whatever reads best, and "beds" would have been wrong at the second level anyway,
 * since a row is not a bed.
 */
@Controller
@RequestMapping("/garden")
public class GardenController {

    private static final Observer observer = Observer.forClass(GardenController.class);

    private final PlantingQuery plantingQuery;
    private final PlantedZoneQuery plantedZoneQuery;
    private final ZoneQuery zoneQuery;

    GardenController(PlantingQuery plantingQuery, PlantedZoneQuery plantedZoneQuery, ZoneQuery zoneQuery) {
        Objects.requireNonNull(plantingQuery, "plantingQuery");
        Objects.requireNonNull(plantedZoneQuery, "plantedZoneQuery");
        Objects.requireNonNull(zoneQuery, "zoneQuery");
        this.plantingQuery = plantingQuery;
        this.plantedZoneQuery = plantedZoneQuery;
        this.zoneQuery = zoneQuery;
    }

    @GetMapping
    String index() {
        return "redirect:/garden/planted-zones";
    }

    /**
     * Garden keeps no catalog of places — it only knows where something was planted, so the list is
     * derived from the plantings rather than enumerated. A zone with nothing ever planted in it is
     * invisible here, which is honest: garden has nothing to say about it.
     * <p>
     * A list answers what it can: a missing or invalid page reads as empty, and a stored planting or an assembled zone that does not hold is counted
     * at WARN and left out, rather than failing the whole page.
     */
    @GetMapping("/planted-zones")
    String plantedZones(Model model) {
        MethodObserver methodObserver = observer.forMethod("plantedZones");
        Page<Planting> plantingPage = plantingQuery.findPage(PageRequest.console(0));
        List<Planting> plantings = methodObserver.state(i -> i
                .valueObject(plantingPage, "plantingPage"))
                .observe(Level.WARN)
                .isNotValid()
                ? List.of()
                : plantingPage.content();
        List<PlantedZone> plantedZones = plantings.stream()
                .filter(methodObserver.validState(Level.WARN, (i, planting) -> i
                        .namedEntity(planting, "planting")))
                .map(Planting::zone)
                .distinct()
                .map(plantedZoneQuery::getByZone)
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i
                        .isPresent(found, "plantedZoneFound")))
                .map(Optional::get)
                .filter(methodObserver.validState(Level.WARN, (i, zone) -> i
                        .readModel(zone, "plantedZone")))
                .toList();
        model.addAttribute("plantedZones", plantedZones);
        model.addAttribute("zoneTitles", zoneTitles(methodObserver, plantedZones.stream()
                .map(PlantedZone::zone)
                .collect(Collectors.toSet())));
        model.addAttribute("today", LocalDate.now());
        return "garden/list";
    }

    @GetMapping("/planted-zones/{zone}")
    String plantedZone(@PathVariable(required = false) ZoneId zone, Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("plantedZone");
        if (methodObserver.arguments(c -> c
                .entityId(zone, "zone"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, "", "/garden/planted-zones");
        }
        Optional<PlantedZone> planted = plantedZoneQuery.getByZone(zone);
        return methodObserver.state(c -> c
                .isPresent(planted, "plantedZoneFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, "", "/garden/planted-zones"))
                .otherwise(() -> plantedZonePage(methodObserver, planted.get(), "", "/garden/planted-zones",
                        model, response));
    }

    /** One row of a zone — the useful grain when a zone holds five boxes. */
    @GetMapping("/planted-zones/{zone}/{row}")
    String row(@PathVariable(required = false) ZoneId zone, @PathVariable SubZoneName row, Model model,
               HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("row");
        if (methodObserver.arguments(c -> c
                .entityId(zone, "zone")
                .entityName(row, "row"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, NamedValues.value(row), "/garden/planted-zones");
        }
        // zone is a validated id, which is why plain concatenation is safe
        String back = "/garden/planted-zones/" + zoneText(zone);
        Optional<PlantedZone> planted = plantedZoneQuery.getBySubZoneName(zone, row);
        return methodObserver.state(c -> c
                .isPresent(planted, "plantedZoneFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, NamedValues.value(row), back))
                .otherwise(() -> plantedZonePage(methodObserver, planted.get(), NamedValues.value(row), back, model,
                        response));
    }

    /** The planted-zone page, or the not-found page when the assembled record does not hold. */
    private String plantedZonePage(MethodObserver methodObserver, PlantedZone planted, String asked,
                                   String back, Model model, HttpServletResponse response) {
        if (methodObserver.state(c -> c
                .readModel(planted, "planted"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, asked, back);
        }
        model.addAttribute("planted", planted);
        model.addAttribute("zoneTitles", zoneTitles(methodObserver, Set.of(planted.zone())));
        model.addAttribute("today", LocalDate.now());
        return "garden/plantedZone";
    }

    /**
     * A counted miss answers a 404 naming what was asked for, with a way back. A zone is never named by its id: an
     * empty name says only that the planted zone is not in the garden.
     */
    private static String notFound(HttpServletResponse response, Model model, String asked, String back) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("name", asked);
        model.addAttribute("back", back);
        return "garden/not-found";
    }

    /** A zone as page text: its id's text. */
    private static String zoneText(ZoneId zone) {
        return NamedValues.value(zone).toString();
    }

    /**
     * The titles of the given zones, one read for the page. A failed read is counted and leaves the page without
     * titles: the templates then show each zone as an unknown zone, never by its id.
     */
    private Map<ZoneId, String> zoneTitles(MethodObserver methodObserver, Set<ZoneId> zones) {
        if (zones.isEmpty()) {
            return Map.of();
        }
        try {
            Map<ZoneId, String> titles = zoneQuery.info().findByNameSet(zones).stream()
                    .filter(methodObserver.validState(Level.WARN, (i, info) -> i
                            .namedEntity(info, "zoneInfo")))
                    .collect(Collectors.toMap(ZoneInfo::id, info -> NamedValues.value(info.name())));
            // a stored zone the zone domain does not list shows as an unknown zone: count each one
            Predicate<ZoneId> listed = methodObserver.validState(Level.WARN, (i, zone) -> i
                    .isTrue(titles.containsKey(zone), "zoneListed"));
            for (ZoneId zone : zones) {
                listed.test(zone);
            }
            return titles;
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("zoneTitleLookup", unavailable, Handling.SWALLOWED);
            return Map.of();
        }
    }
}
