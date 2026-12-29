package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.events.DomainEvents;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The admin's Redescribe button on a vertebrate order, family, genus or species page whose description is still the
 * placeholder: requests {@link VertebrateRanksToDescribe} for the rank, so the background worker writes it again from
 * EOL's facts, and lands back on the page with a notice that it is being written. It is the only one to ask for a
 * species: the identification receiver describes the species it identifies inline and never queues one. Admin-only by
 * its {@code /admin/} path (the app's security chain); the pages show the button only to an admin. The edge checks
 * what it can before asking: a malformed name, a rank the catalogue does not hold, or a description that is not a
 * placeholder is answered with a notice here and counted at INFO. A rank that changed after the read is the worker's
 * to skip. Mirrors insects' {@code InsectRedescribeController}.
 */
@Controller
public class VertebrateRedescribeController {

    private static final Observer observer = Observer.forClass(VertebrateRedescribeController.class);

    static final String NOTICE = "redescribeNotice";

    static final String BEING_WRITTEN = "The description is being written: refresh in a moment.";
    static final String NOT_A_PLACEHOLDER = "That description is not a placeholder, so it was left as it is.";
    static final String NOT_FOUND = "That rank is not in the catalogue.";

    private final VertebrateQuery vertebrateQuery;
    private final DomainEvents events;

    VertebrateRedescribeController(VertebrateQuery vertebrateQuery, DomainEvents events) {
        this.vertebrateQuery = vertebrateQuery;
        this.events = events;
    }

    @PostMapping("/admin/vertebrates/orders/{name}/redescribe")
    String redescribeOrder(@PathVariable VertebrateOrderName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeOrder");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/vertebrates/orders", redirect);
        }
        return redescribe(methodObserver, name, () -> vertebrateQuery.orders().getByName(name)
                        .map(one -> one.description()),
                "/vertebrates/orders/" + NamedValues.value(name), "/vertebrates/orders", redirect);
    }

    @PostMapping("/admin/vertebrates/families/{name}/redescribe")
    String redescribeFamily(@PathVariable VertebrateFamilyName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeFamily");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/vertebrates/families", redirect);
        }
        return redescribe(methodObserver, name, () -> vertebrateQuery.families().getByName(name)
                        .map(one -> one.description()),
                "/vertebrates/families/" + NamedValues.value(name), "/vertebrates/families", redirect);
    }

    @PostMapping("/admin/vertebrates/genera/{name}/redescribe")
    String redescribeGenus(@PathVariable VertebrateGenusName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeGenus");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/vertebrates/genera", redirect);
        }
        return redescribe(methodObserver, name, () -> vertebrateQuery.genera().getByName(name)
                        .map(one -> one.description()),
                "/vertebrates/genera/" + NamedValues.value(name), "/vertebrates/genera", redirect);
    }

    @PostMapping("/admin/vertebrates/species/{name}/redescribe")
    String redescribeSpecies(@PathVariable VertebrateSpeciesName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeSpecies");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/vertebrates", redirect);
        }
        return redescribe(methodObserver, name, () -> vertebrateQuery.species().getByName(name)
                        .map(one -> one.description()),
                "/vertebrates/" + NamedValues.value(name), "/vertebrates", redirect);
    }

    private static String notFound(String listPage, RedirectAttributes redirect) {
        redirect.addFlashAttribute(NOTICE, NOT_FOUND);
        return "redirect:" + listPage;
    }

    private String redescribe(MethodObserver methodObserver, VertebrateRankName rank,
                              Supplier<Optional<Description>> read,
                              String page,
                              String listPage, RedirectAttributes redirect) {
        Optional<Description> held = read.get();
        if (methodObserver.state(s -> s
                .isPresent(held, "rankCatalogued"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound(listPage, redirect);
        }
        if (methodObserver.state(s -> s
                .isTrue(held.get().isPlaceholderText(), "isPlaceholder"))
                .observe(Level.INFO)
                .isNotValid()) {
            redirect.addFlashAttribute(NOTICE, NOT_A_PLACEHOLDER);
            return "redirect:" + page;
        }
        events.request(VertebrateRanksToDescribe.of(Set.of(rank)));
        redirect.addFlashAttribute(NOTICE, BEING_WRITTEN);
        return "redirect:" + page;
    }
}
