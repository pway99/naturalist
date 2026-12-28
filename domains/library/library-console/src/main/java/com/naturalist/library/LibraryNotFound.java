package com.naturalist.library;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ui.Model;

/**
 * The answer every library detail page gives a slug that names nothing it can show: a 404 with the
 * {@code library/not-found} page, which says what was asked for and links back to its list. The
 * handler has already counted the refusal (B1); this only renders it.
 */
public final class LibraryNotFound {

    private static final Observer observer = Observer.forClass(LibraryNotFound.class);

    private LibraryNotFound() {
    }

    /**
     * Sets a 404 and fills the model for the not-found page.
     *
     * @param kind what the page shows, in words ("concept", "glossary term", "clade")
     * @param name the slug as the request gave it; {@code null} or blank renders as empty
     * @param back the list page to link back to
     */
    public static String page(HttpServletResponse response, Model model, String kind, String name, String back) {
        MethodObserver methodObserver = observer.forMethod("page");
        methodObserver.arguments(i -> i
                .notNull(response, "response")
                .notNull(model, "model")
                .notBlank(kind, "kind")
                .notBlank(back, "back"))
                .throwWhenInvalid();
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        model.addAttribute("kind", kind);
        // the request named nothing: the page says so without a name
        model.addAttribute("name", methodObserver.arguments(i -> i
                .notBlank(name, "name"))
                .observe(Level.INFO)
                .whenValid(() -> name)
                .otherwise(() -> ""));
        model.addAttribute("back", back);
        return "library/not-found";
    }
}
