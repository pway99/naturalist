package com.naturalist.soil;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.GlossaryTerm;
import com.naturalist.library.GlossaryTermQuery;
import com.naturalist.library.GlossaryLinker;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.soil.catalog.NutrientChemistryLinks;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneQuery;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Read-only viewer for the garden's soil profiles: a list of profiles and a per-profile detail
 * page showing each dated analysis's nutrient panel and physical characteristics.
 */
@Controller
@RequestMapping("/soil")
public class SoilsController {

    private static final Observer observer = Observer.forClass(SoilsController.class);

    private final SoilProfileInfoQuery soilProfileInfoQuery;
    private final SoilProfileQuery soilProfileQuery;
    private final GlossaryLinker glossaryLinker;
    private final NutrientChemistryLinks chemistryLinks;
    private final ZoneQuery zoneQuery;

    SoilsController(Catalog catalog,
                    EntityRefLinker linker,
                    SoilProfileInfoQuery soilProfileInfoQuery,
                    SoilProfileQuery soilProfileQuery,
                    GlossaryTermQuery glossaryTermQuery,
                    ZoneQuery zoneQuery) {
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(linker, "linker");
        Objects.requireNonNull(soilProfileInfoQuery, "soilProfileInfoQuery");
        Objects.requireNonNull(soilProfileQuery, "soilProfileQuery");
        Objects.requireNonNull(glossaryTermQuery, "glossaryTermQuery");
        Objects.requireNonNull(zoneQuery, "zoneQuery");
        this.soilProfileInfoQuery = soilProfileInfoQuery;
        this.soilProfileQuery = soilProfileQuery;
        this.zoneQuery = zoneQuery;
        // Vocabulary for the inline definition popovers on the profile page. Same glossary the
        // insect Field Marks link against; loaded from the shared in-memory library context.
        // A missing or invalid page is counted and read as no vocabulary: the pages render without popovers.
        Page<GlossaryTerm> glossaryPage = glossaryTermQuery.findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE));
        this.glossaryLinker = GlossaryLinker.of(observer.state("constructor", i -> i
                .valueObject(glossaryPage, "glossaryPage"))
                .observe(Level.WARN)
                .isNotValid()
                ? List.of()
                : glossaryPage.content());
        // Nutrient rows link to the substance each measures, resolved through the
        // cross-domain catalog seam — soil-console never depends on chemistry.
        this.chemistryLinks = NutrientChemistryLinks.of(catalog, linker);
    }

    @GetMapping
    String index() {
        return "redirect:/soil/profiles";
    }

    @GetMapping("/profiles")
    String profiles(Model model) {
        MethodObserver methodObserver = observer.forMethod("profiles");
        // a list answers what it can: a missing or invalid page is counted and read as empty; an invalid stored info,
        // or a profile that does not assemble or assembles invalid, is counted and left out
        Page<SoilProfileInfo> infoPage = soilProfileInfoQuery.findPage(PageRequest.console(0));
        List<SoilProfileInfo> infos = methodObserver.state(i -> i
                .valueObject(infoPage, "infoPage"))
                .observe(Level.WARN)
                .isNotValid()
                ? List.of()
                : infoPage.content();
        List<SoilProfile> profiles = infos.stream()
                .filter(methodObserver.validState(Level.WARN, (i, info) -> i
                        .namedEntity(info, "info")))
                .map(info -> soilProfileQuery.getBySoilProfileName(info.name()))
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i
                        .isPresent(found, "soilProfileAssembled")))
                .map(Optional::get)
                .filter(methodObserver.validState(Level.WARN, (i, profile) -> i
                        .readModel(profile, "profile")))
                .toList();
        model.addAttribute("profiles", profiles);
        model.addAttribute("zoneTitles", zoneTitles(methodObserver, profiles.stream()
                .map(profile -> profile.info().zone())
                .collect(Collectors.toSet())));
        return "soil/list";
    }

    @GetMapping("/profiles/{name}")
    String profileDetail(@PathVariable("name") SoilProfileName name, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("profileDetail");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name);
        }
        Optional<SoilProfile> profile = soilProfileQuery.getBySoilProfileName(name);
        if (methodObserver.state(i -> i
                .isPresent(profile, "knownSoilProfile"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(response, model, name);
        }
        SoilProfile found = profile.get();
        // an invalid stored profile is counted to fix and still shown: the page renders what it holds
        methodObserver.state(i -> i
                .readModel(found, "profile"))
                .observe(Level.WARN);
        model.addAttribute("profile", found);
        ZoneId storedZone = found.info().zone();
        model.addAttribute("zoneTitles", zoneTitles(methodObserver, storedZone == null ? Set.of() : Set.of(storedZone)));
        model.addAttribute("glossaryLinker", glossaryLinker);
        model.addAttribute("chemistryLinks", chemistryLinks);
        return "soil/profile";
    }

    /**
     * Answers a request for a profile the soil records do not hold with the not-found page and a 404. The caller
     * has already observed why (invalid slug or unknown name).
     */
    private static String notFound(HttpServletResponse response, Model model, SoilProfileName name) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("kind", "soil profile");
        model.addAttribute("name", NamedValues.value(name));
        return "soil/not-found";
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
