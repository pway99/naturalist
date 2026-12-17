package com.naturalist.arachnids;

import com.naturalist.ddd.NamedValues;
import com.naturalist.events.DomainEvents;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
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
 * The admin's Redescribe button on an arachnid order, family, genus or species page whose description is still the
 * placeholder: publishes {@link ArachnidRanksToDescribe} for the rank, so the background worker writes it again from
 * EOL's facts, and lands back on the page with a notice that it is being written. It is the only publisher of a
 * species: the identification receiver describes the species it identifies inline and never queues one. Admin-only by
 * its {@code /admin/} path (the app's security chain); the pages show the button only to an admin. The edge checks
 * what it can before publishing: a malformed name, a rank the catalogue does not hold, or a description that is not a
 * placeholder is answered with a notice here and counted at INFO. A rank that changed after the read is the worker's
 * to skip. Mirrors insects' {@code InsectRedescribeController}.
 */
@Controller
public class ArachnidRedescribeController {

    private static final Observer observer = Observer.forClass(ArachnidRedescribeController.class);

    static final String NOTICE = "redescribeNotice";

    static final String BEING_WRITTEN = "The description is being written: refresh in a moment.";
    static final String NOT_A_PLACEHOLDER = "That description is not a placeholder, so it was left as it is.";
    static final String NOT_FOUND = "That rank is not in the catalogue.";

    private final ArachnidQuery arachnidQuery;
    private final DomainEvents events;

    ArachnidRedescribeController(ArachnidQuery arachnidQuery, DomainEvents events) {
        Objects.requireNonNull(arachnidQuery, "arachnidQuery");
        Objects.requireNonNull(events, "events");
        this.arachnidQuery = arachnidQuery;
        this.events = events;
    }

    @PostMapping("/admin/arachnids/orders/{name}/redescribe")
    String redescribeOrder(@PathVariable ArachnidOrderName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeOrder");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/arachnids/orders", redirect);
        }
        return redescribe(methodObserver, name, () -> arachnidQuery.orders().getByName(name)
                        .map(one -> one.description()),
                "/arachnids/orders/" + NamedValues.value(name), "/arachnids/orders", redirect);
    }

    @PostMapping("/admin/arachnids/families/{name}/redescribe")
    String redescribeFamily(@PathVariable ArachnidFamilyName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeFamily");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/arachnids/families", redirect);
        }
        return redescribe(methodObserver, name, () -> arachnidQuery.families().getByName(name)
                        .map(one -> one.description()),
                "/arachnids/families/" + NamedValues.value(name), "/arachnids/families", redirect);
    }

    @PostMapping("/admin/arachnids/genera/{name}/redescribe")
    String redescribeGenus(@PathVariable ArachnidGenusName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeGenus");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/arachnids/orders", redirect);
        }
        return redescribe(methodObserver, name, () -> arachnidQuery.genera().getByName(name)
                        .map(one -> one.description()),
                "/arachnids/genera/" + NamedValues.value(name), "/arachnids/orders", redirect);
    }

    @PostMapping("/admin/arachnids/species/{name}/redescribe")
    String redescribeSpecies(@PathVariable ArachnidSpeciesName name, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribeSpecies");
        if (methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .observe(Level.INFO)
                .isNotValid()) {
            return notFound("/arachnids", redirect);
        }
        return redescribe(methodObserver, name, () -> arachnidQuery.species().getByName(name)
                        .map(one -> one.description()),
                "/arachnids/" + NamedValues.value(name), "/arachnids", redirect);
    }

    private static String notFound(String listPage, RedirectAttributes redirect) {
        redirect.addFlashAttribute(NOTICE, NOT_FOUND);
        return "redirect:" + listPage;
    }

    private String redescribe(MethodObserver methodObserver, ArachnidRankName rank,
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
        events.publish(ArachnidRanksToDescribe.of(Set.of(rank)));
        redirect.addFlashAttribute(NOTICE, BEING_WRITTEN);
        return "redirect:" + page;
    }
}
