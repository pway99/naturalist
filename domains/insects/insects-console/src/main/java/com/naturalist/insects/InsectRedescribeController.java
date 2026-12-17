package com.naturalist.insects;

import com.naturalist.data.SuppressRepeatedSelect;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The admin's Redescribe button on an insect order, family or genus page whose description is still the placeholder:
 * has {@link InsectCommand.DescriptionCommand} write it again from EOL's facts, and lands back on the page with a
 * notice saying what happened. Admin-only by its {@code /admin/} path (the app's security chain); the pages show the
 * button only to an admin. The edge checks what it can before calling the command: a malformed name, a rank the
 * catalogue does not hold, or a description that is not a placeholder is answered with a notice here and counted at
 * INFO. A refusal only the command could detect (the text changed since the read, a description not written) was counted where the command threw it; it is caught here and
 * answered with a notice, not counted again.
 */
@Controller
public class InsectRedescribeController {

    private static final Observer observer = Observer.forClass(InsectRedescribeController.class);

    static final String NOTICE = "redescribeNotice";

    static final String REDESCRIBED = "Rewrote the description from the Encyclopedia of Life.";
    static final String NOT_A_PLACEHOLDER = "That description is not a placeholder, so it was left as it is.";
    static final String NOT_WRITTEN = "The description could not be written, so the placeholder stays.";
    static final String NOT_FOUND = "That rank is not in the catalogue.";

    private final InsectQuery insectQuery;
    private final InsectCommand insectCommand;

    InsectRedescribeController(InsectQuery insectQuery, InsectCommand insectCommand) {
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(insectCommand, "insectCommand");
        this.insectQuery = insectQuery;
        this.insectCommand = insectCommand;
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

    private static String notFound(String listPage, RedirectAttributes redirect) {
        redirect.addFlashAttribute(NOTICE, NOT_FOUND);
        return "redirect:" + listPage;
    }

    @SuppressRepeatedSelect(reason = "When the command refuses, the rank is read once more to say why (gone, no longer a "
            + "placeholder, or refused at save); the first read happened before the command wrote or refused.")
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
        try {
            insectCommand.descriptions().redescribe(rank);
            redirect.addFlashAttribute(NOTICE, REDESCRIBED);
        } catch (InvariantViolationException refused) {
            // refused by the command, which counted it where it threw: the rank may be gone (a race), no longer a
            // placeholder, or the save refused; one read says which, and the page answers it
            Optional<Description> now = read.get();
            if (now.isEmpty()) {
                return notFound(listPage, redirect);
            }
            redirect.addFlashAttribute(NOTICE,
                    RankDescriptionWriter.isPlaceholder(now.get()) ? NOT_WRITTEN : NOT_A_PLACEHOLDER);
            return "redirect:" + page;
        } catch (DescriptionNotWrittenException notWritten) {
            // the placeholder stays (counted by the command where it threw): the page says so
            redirect.addFlashAttribute(NOTICE, NOT_WRITTEN);
            return "redirect:" + page;
        }
        return "redirect:" + page;
    }
}
