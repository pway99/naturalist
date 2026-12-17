package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.events.DomainEvents;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The admin's Redescribe button on an insect order, family, genus or species page whose description is still the
 * placeholder: publishes {@link InsectRanksToDescribe} for the rank, so the background worker writes it again from
 * EOL's facts, and lands back on the page with a notice that it is being written. It is the only publisher of a
 * species: the identification receivers describe the species they identify inline and never queue one. Admin-only by
 * its {@code /admin/} path (the app's security chain); the pages show the button only to an admin. The edge checks
 * what it can before publishing: a malformed name, a rank the catalogue does not hold, or a description that is not a
 * placeholder is answered with a notice here and counted at INFO. A rank that changed after the read is the worker's
 * to skip.
 */
@Controller
public class InsectRedescribeController {

    private static final Observer observer = Observer.forClass(InsectRedescribeController.class);

    static final String NOTICE = "redescribeNotice";

    static final String BEING_WRITTEN = "The description is being written: refresh in a moment.";
    static final String NOT_A_PLACEHOLDER = "That description is not a placeholder, so it was left as it is.";
    static final String NOT_FOUND = "That rank is not in the catalogue.";

    private final InsectQuery insectQuery;
    private final DomainEvents events;

    InsectRedescribeController(InsectQuery insectQuery, DomainEvents events) {
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(events, "events");
        this.insectQuery = insectQuery;
        this.events = events;
    }

    @PostMapping("/admin/insects/orders/{name}/redescribe")
    String redescribeOrder(@PathVariable InsectOrderName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeOrder");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/insects/orders", redirect);
        }
        return redescribe(methodObserver, name, () -> insectQuery.orders().getByName(name)
                        .map(info -> info.description()),
                "/insects/orders/" + NamedValues.value(name), "/insects/orders", redirect);
    }

    @PostMapping("/admin/insects/families/{name}/redescribe")
    String redescribeFamily(@PathVariable InsectFamilyName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeFamily");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/insects/families", redirect);
        }
        return redescribe(methodObserver, name, () -> insectQuery.families().getByName(name)
                        .map(info -> info.description()),
                "/insects/families/" + NamedValues.value(name), "/insects/families", redirect);
    }

    @PostMapping("/admin/insects/genera/{name}/redescribe")
    String redescribeGenus(@PathVariable InsectGenusName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeGenus");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/insects/genera", redirect);
        }
        return redescribe(methodObserver, name, () -> insectQuery.genera().getByName(name)
                        .map(info -> info.description()),
                "/insects/genera/" + NamedValues.value(name), "/insects/genera", redirect);
    }

    @PostMapping("/admin/insects/species/{name}/redescribe")
    String redescribeSpecies(@PathVariable InsectSpeciesName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeSpecies");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/insects/species", redirect);
        }
        return redescribe(methodObserver, name, () -> insectQuery.species().getByName(name)
                        .map(info -> info.description()),
                "/insects/" + NamedValues.value(name), "/insects/species", redirect);
    }

    private static String notFound(String listPage, RedirectAttributes redirect) {
        redirect.addFlashAttribute(NOTICE, NOT_FOUND);
        return "redirect:" + listPage;
    }

    private String redescribe(MethodObserver methodObserver, InsectRankName rank,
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
                .isTrue(RankDescriptionWriter.isPlaceholder(held.get()), "isPlaceholder"))
                .observe(Level.INFO)
                .isNotValid()) {
            redirect.addFlashAttribute(NOTICE, NOT_A_PLACEHOLDER);
            return "redirect:" + page;
        }
        events.publish(InsectRanksToDescribe.of(Set.of(rank)));
        redirect.addFlashAttribute(NOTICE, BEING_WRITTEN);
        return "redirect:" + page;
    }
}
