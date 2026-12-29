package com.naturalist.ecology.console;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Answers a journal request that went over the multipart caps with the "too large" page. The container refuses
 * such a request while the dispatcher resolves the multipart body, before any controller is chosen, so the
 * handler here is the only place that can answer it: it is not limited to {@link JournalController}, and it
 * rethrows (leaving Spring's own 413 answer) for any path outside {@code /journal}.
 */
@ControllerAdvice
public class JournalUploadAdvice {

    private static final Observer observer = Observer.forClass(JournalUploadAdvice.class);

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    String tooLarge(MaxUploadSizeExceededException tooLarge, HttpServletRequest request, HttpServletResponse response) {
        MethodObserver methodObserver = observer.forMethod("tooLarge");
        methodObserver.arguments(i -> i
                .notNull(tooLarge, "tooLarge"))
                .throwWhenInvalid();
        String path = request.getRequestURI();
        boolean journalPath = path != null && (path.equals("/journal") || path.startsWith("/journal/"));
        // outside the journal, Spring's own answer stands: the refusal is counted, then rethrown to it
        methodObserver.state(i -> i.isTrue(journalPath, "journalPath")).throwWhenInvalid(Level.INFO, () -> tooLarge);
        // the caller's request was over the cap: the naturalist is told to send fewer photos
        methodObserver.refused("requestWithinCap").observe(Level.INFO);
        response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        return "ecology/too-large";
    }
}
