package com.naturalist.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.console.challenge.ChallengeGate;
import com.naturalist.console.graph.GraphFocus;
import com.naturalist.console.graph.GraphView;
import com.naturalist.console.graph.ZoneScopedGraphQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import tools.jackson.databind.json.JsonMapper;

import java.util.Objects;
import java.util.Optional;

@Controller
class HomeController {

    private static final Observer observer = Observer.forClass(HomeController.class);

    private final ChallengeGate challenge;
    private final RelationshipGraph graph;
    private final EntityRefLinker linker;
    private final JsonMapper json;
    private final ZoneScopedGraphQuery zoneScope;

    HomeController(ChallengeGate challenge, RelationshipGraph graph, EntityRefLinker linker, JsonMapper json,
                   ZoneScopedGraphQuery zoneScope) {
        this.challenge = Objects.requireNonNull(challenge, "challenge");
        this.graph = Objects.requireNonNull(graph, "graph");
        this.linker = Objects.requireNonNull(linker, "linker");
        this.json = Objects.requireNonNull(json, "json");
        this.zoneScope = Objects.requireNonNull(zoneScope, "zoneScope");
    }

    /**
     * The home page centres its relationship graph on {@code focus} ({@code <domain>/<slug>}). A focus
     * that names nothing focusable falls back to the swallowtail, with a note saying so: the home page
     * never answers a bad link with an error. A {@code zone} the viewer can see scopes the graph to it and is handed
     * on to the script; any other {@code zone} is ignored ({@link ZoneScopedGraphQuery}).
     */
    @GetMapping("/")
    String home(@RequestParam(value = "focus", required = false) String focus,
                @RequestParam(value = "zone", required = false) @Nullable ZoneId zone,
                HttpServletRequest request, Model model) {
        MethodObserver methodObserver = observer.forMethod("home");
        // a zone in the URL that does not bind, or is not a valid id, is the caller's bad link: counted where it
        // arrives, and the public graph is the answer
        boolean zoneReadable = !methodObserver.arguments(i -> i
                .isTrue(request.getParameter("zone") == null || zone != null, "zoneReadable")
                .whenNotNull(zone, z -> z.entityId(zone, "zone")))
                .observe(Level.INFO)
                .isNotValid();
        @Nullable ZoneId scope = zoneReadable ? zone : null;
        // a malformed or stale focus from outside is expected traffic (INFO), answered with the default graph;
        // a provider that resolved it to a broken ref is ours to fix (WARN), answered the same way
        boolean focusWellFormed = focus != null && !methodObserver.arguments(i -> i
                .maxLength(focus, GraphFocus.MAX_LENGTH, "focus")
                .isTrue(focus, GraphFocus::wellFormed, "focusShape"))
                .observe(Level.INFO)
                .isNotValid();
        Optional<EntityRef> resolved = focusWellFormed ? GraphFocus.resolve(graph, focus) : Optional.empty();
        boolean focusResolved = focusWellFormed && !methodObserver.state(s -> s.isPresent(resolved, "focusResolvable"))
                .observe(Level.INFO)
                .isNotValid();
        boolean focusUsable = focusResolved && !methodObserver.state(s -> s.valueObject(resolved.get(), "resolvedFocus"))
                .observe(Level.WARN)
                .isNotValid();
        boolean focusMissing = focus != null && !focusUsable;
        Optional<EntityRef> centre = focusUsable ? resolved : GraphFocus.resolve(graph, GraphFocus.DEFAULT);
        // our own catalog lost its starting entry, or resolved it to a broken ref: the page still renders,
        // without a graph
        boolean centreUsable = !methodObserver.state(s -> s
                .isPresent(centre, "defaultFocusResolvable")
                .whenNotNull(centre.orElse(null), c -> c.valueObject(centre.get(), "centre")))
                .observe(Level.WARN)
                .isNotValid();
        GraphView view = centreUsable
                ? zoneScope.scoped(GraphView.of(graph.around(centre.get()), linker), scope, request) : null;
        model.addAttribute("graphView", view);
        model.addAttribute("graphJson", view == null ? "" : scriptSafe(json.writeValueAsString(view)));
        model.addAttribute("focusMissing", focusMissing);
        return "home";
    }

    /**
     * JSON that can sit inside a {@code <script>} element: {@code <}, {@code >} and {@code &} become
     * JSON unicode escapes, so no text in the data (a description holding {@code </script>}) can end
     * the element early. The escapes read back as the same characters.
     */
    static String scriptSafe(String json) {
        observer.arguments("scriptSafe", i -> i.notNull(json, "json")).throwWhenInvalid();
        return json.replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");
    }

    @GetMapping("/login")
    String login(
            @RequestParam(value = "error", required = false) String error,
            @RequestParam(value = "logout", required = false) String logout,
            @RequestParam(value = "challenge", required = false) String challengeFailed,
            @RequestParam(value = "unavailable", required = false) String challengeUnavailable,
            @RequestParam(value = "reset", required = false) String passwordReset,
            HttpServletRequest request,
            Model model
    ) {
        model.addAttribute("error", error != null ? error : "");
        model.addAttribute("logout", logout != null ? logout : "");
        // Fixed text in the template; the parameter's value is never rendered.
        model.addAttribute("passwordChanged", passwordReset != null);
        model.addAttribute("challengeSiteKey", challenge.siteKey());
        // Fixed text chosen by which parameter is present: the query value is never rendered.
        if (challengeUnavailable != null) {
            model.addAttribute("challengeMessage",
                    "We couldn't confirm your browser just now — please try again in a moment.");
        } else if (challengeFailed != null) {
            model.addAttribute("challengeMessage", "Please complete the verification and try again.");
        }
        CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrf != null) {
            model.addAttribute("_csrf", csrf);
        }
        return "login";
    }
}
