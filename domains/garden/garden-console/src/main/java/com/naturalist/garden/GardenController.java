package com.naturalist.garden;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Read-only viewer for what is growing in the garden: the planted zones, and what went into each.
 * <p>
 * Routes follow the model rather than a friendlier synonym. A URL is an addressable contract, not
 * page copy — {@code /garden/planted-zones/backyard/backyard-south} stays true when the heading
 * above it says whatever reads best, and "beds" would have been wrong at the second level anyway,
 * since a row is not a bed.
 */
@Controller
@RequestMapping("/garden")
public class GardenController {

    private static final Observer observer = Observer.forClass(GardenController.class);

    private final PlantingQuery plantingQuery;
    private final PlantedZoneQuery plantedZoneQuery;

    GardenController(PlantingQuery plantingQuery, PlantedZoneQuery plantedZoneQuery) {
        Objects.requireNonNull(plantingQuery, "plantingQuery");
        Objects.requireNonNull(plantedZoneQuery, "plantedZoneQuery");
        this.plantingQuery = plantingQuery;
        this.plantedZoneQuery = plantedZoneQuery;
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
                .filter(planting -> !methodObserver.state(i -> i
                        .namedEntity(planting, "planting"))
                        .observe(Level.WARN)
                        .isNotValid())
                .map(Planting::zoneName)
                .distinct()
                .map(plantedZoneQuery::getByZoneName)
                .filter(found -> !methodObserver.state(i -> i
                        .isPresent(found, "plantedZoneFound"))
                        .observe(Level.WARN)
                        .isNotValid())
                .map(Optional::get)
                .filter(zone -> !methodObserver.state(i -> i
                        .readModel(zone, "plantedZone"))
                        .observe(Level.WARN)
                        .isNotValid())
                .toList();
        model.addAttribute("plantedZones", plantedZones);
        model.addAttribute("today", LocalDate.now());
        return "garden/list";
    }

    @GetMapping("/planted-zones/{zone}")
    String plantedZone(@PathVariable ZoneName zone, Model model, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("plantedZone");
        if (methodObserver.arguments(c -> c
                .entityName(zone, "zone"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, zone, "/garden/planted-zones");
        }
        Optional<PlantedZone> planted = plantedZoneQuery.getByZoneName(zone);
        return methodObserver.state(c -> c
                .isPresent(planted, "plantedZoneFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, zone, "/garden/planted-zones"))
                .otherwise(() -> plantedZonePage(methodObserver, planted.get(), zone, "/garden/planted-zones",
                        model, response));
    }

    /** One row of a zone — the useful grain when a zone holds five boxes. */
    @GetMapping("/planted-zones/{zone}/{row}")
    String row(@PathVariable ZoneName zone, @PathVariable SubZoneName row, Model model,
               HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("row");
        if (methodObserver.arguments(c -> c
                .entityName(zone, "zone")
                .entityName(row, "row"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, row, "/garden/planted-zones");
        }
        // zone is a validated slug, which is why plain concatenation is safe
        String back = "/garden/planted-zones/" + NamedValues.value(zone);
        Optional<PlantedZone> planted = plantedZoneQuery.getBySubZoneName(zone, row);
        return methodObserver.state(c -> c
                .isPresent(planted, "plantedZoneFound"))
                .observe(Level.INFO)
                .whenNotValid(() -> notFound(response, model, row, back))
                .otherwise(() -> plantedZonePage(methodObserver, planted.get(), row, back, model, response));
    }

    /** The planted-zone page, or the not-found page when the assembled record does not hold. */
    private static String plantedZonePage(MethodObserver methodObserver, PlantedZone planted, EntityName slug,
                                          String back, Model model, HttpServletResponse response) {
        if (methodObserver.state(c -> c
                .readModel(planted, "planted"))
                .observe(Level.WARN)
                .isNotValid()) {
            return notFound(response, model, slug, back);
        }
        model.addAttribute("planted", planted);
        model.addAttribute("today", LocalDate.now());
        return "garden/plantedZone";
    }

    /** A counted miss answers a 404 naming what was asked for, with a way back. */
    private static String notFound(HttpServletResponse response, Model model, EntityName name, String back) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("name", NamedValues.value(name));
        model.addAttribute("back", back);
        return "garden/not-found";
    }
}
