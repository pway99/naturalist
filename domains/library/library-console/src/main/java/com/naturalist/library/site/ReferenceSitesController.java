package com.naturalist.library.site;

import com.naturalist.library.LibraryCommand;
import com.naturalist.library.ReferenceSite;
import com.naturalist.library.ReferenceSiteHost;
import com.naturalist.library.ReferenceSiteId;
import com.naturalist.library.ReferenceSiteListedException;
import com.naturalist.library.ReferenceSiteQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * The administrator's list of the sites a model's suggested reference page may point to, at
 * {@code /admin/reference-sites}. The app secures {@code /admin/**}; this controller carries no security.
 */
@Controller
public class ReferenceSitesController {

    private static final String PAGE = "/admin/reference-sites";

    /** The query values the page reads to say why nothing changed. */
    static final String MALFORMED = "malformed";
    static final String LISTED = "listed";
    static final String NOT_REMOVED = "not-removed";

    private static final Observer observer = Observer.forClass(ReferenceSitesController.class);

    private final ReferenceSiteQuery referenceSiteQuery;
    private final LibraryCommand libraryCommand;

    ReferenceSitesController(ReferenceSiteQuery referenceSiteQuery, LibraryCommand libraryCommand) {
        this.referenceSiteQuery = referenceSiteQuery;
        this.libraryCommand = libraryCommand;
    }

    @GetMapping(PAGE)
    String list(@RequestParam(name = "error", required = false) String error, Model model) {
        List<ReferenceSite> sites = referenceSiteQuery.all().stream()
                // an invalid stored site allows no page: it is counted and left out
                .filter(observer.validState("list", Level.WARN, (i, site) -> i
                        .namedEntity(site, "site")))
                .toList();
        model.addAttribute("sites", sites);
        model.addAttribute("notice", noticeOf(error));
        return "admin/reference-sites";
    }

    @PostMapping(PAGE)
    String add(@RequestParam(name = "host", required = false) ReferenceSiteHost host) {
        MethodObserver methodObserver = observer.forMethod("add");
        // a missing or malformed host reaches this check
        if (methodObserver.arguments(i -> i
                .namedValue(host, "host"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:" + PAGE + "?error=" + MALFORMED;
        }
        try {
            libraryCommand.referenceSites().add(host);
        } catch (ReferenceSiteListedException listed) {
            methodObserver.refused("hostNotListed").observe(Level.INFO);
            return "redirect:" + PAGE + "?error=" + LISTED;
        }
        return "redirect:" + PAGE;
    }

    @PostMapping(PAGE + "/{id}/remove")
    String remove(@PathVariable(required = false) ReferenceSiteId id) {
        // an id whose text does not read converts to null: required = false lets it reach this check
        if (observer.arguments("remove", i -> i
                .entityId(id, "id"))
                .observe(Level.INFO)
                .isNotValid()) {
            return "redirect:" + PAGE + "?error=" + NOT_REMOVED;
        }
        libraryCommand.referenceSites().remove(id);
        return "redirect:" + PAGE;
    }

    /** The words for an error value this controller wrote; any other text says nothing. */
    private static String noticeOf(String error) {
        return switch (error) {
            case MALFORMED -> "Nothing was added: enter a site name such as inaturalist.org, without https:// or a path.";
            case LISTED -> "Nothing was added: that site is already on the list.";
            case NOT_REMOVED -> "Nothing was removed: that is not a site on the list.";
            case null, default -> null;
        };
    }
}
