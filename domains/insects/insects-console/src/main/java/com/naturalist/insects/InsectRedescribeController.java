package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Objects;

/**
 * The admin's Redescribe button on an insect order, family or genus page whose description is still the placeholder:
 * has {@link InsectCommand.DescriptionCommand} write it again from EOL's facts, and lands back on the page with a
 * notice saying what happened. Admin-only by its {@code /admin/} path (the app's security chain); the pages show the
 * button only to an admin. The command counts a refusal where it throws it; this controller notices the refusal it
 * caught and answers it with a notice.
 */
@Controller
public class InsectRedescribeController {

    private static final Observer observer = Observer.forClass(InsectRedescribeController.class);

    static final String NOTICE = "redescribeNotice";

    static final String REDESCRIBED = "Rewrote the description from the Encyclopedia of Life.";
    static final String NOT_A_PLACEHOLDER = "That description is not a placeholder, so it was left as it is.";
    static final String NOT_WRITTEN = "The description could not be written, so the placeholder stays.";

    private final InsectCommand insectCommand;

    InsectRedescribeController(InsectCommand insectCommand) {
        Objects.requireNonNull(insectCommand, "insectCommand");
        this.insectCommand = insectCommand;
    }

    @PostMapping("/admin/insects/orders/{name}/redescribe")
    String redescribeOrder(@PathVariable InsectOrderName name, RedirectAttributes redirect) {
        return redescribe(name, "/insects/orders/" + NamedValues.value(name), redirect);
    }

    @PostMapping("/admin/insects/families/{name}/redescribe")
    String redescribeFamily(@PathVariable InsectFamilyName name, RedirectAttributes redirect) {
        return redescribe(name, "/insects/families/" + NamedValues.value(name), redirect);
    }

    @PostMapping("/admin/insects/genera/{name}/redescribe")
    String redescribeGenus(@PathVariable InsectGenusName name, RedirectAttributes redirect) {
        return redescribe(name, "/insects/genera/" + NamedValues.value(name), redirect);
    }

    private String redescribe(InsectRankName rank, String page, RedirectAttributes redirect) {
        MethodObserver methodObserver = observer.forMethod("redescribe");
        String notice;
        try {
            insectCommand.descriptions().redescribe(rank);
            notice = REDESCRIBED;
        } catch (InvariantViolationException refused) {
            // the rank holds real text, is not catalogued, or is no order, family or genus: the page says so
            methodObserver.noticeError("redescribe", refused, Handling.SWALLOWED);
            notice = NOT_A_PLACEHOLDER;
        } catch (DescriptionNotWrittenException notWritten) {
            // the placeholder stays: the page says so
            methodObserver.noticeError("redescribe", notWritten, Handling.SWALLOWED);
            notice = NOT_WRITTEN;
        }
        redirect.addFlashAttribute(NOTICE, notice);
        return "redirect:" + page;
    }
}
