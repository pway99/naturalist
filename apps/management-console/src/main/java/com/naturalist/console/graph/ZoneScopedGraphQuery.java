package com.naturalist.console.graph;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.ZoneSightings;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneQuery;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Scopes the home graph to a zone ({@code ?zone=}), for {@code GET /graph} and the home page alike: the viewer's own
 * sightings there laid over the graph ({@link ZoneOverlay}). Only a signed-in viewer who can see the zone gets the
 * overlay. A zone that is malformed, asked for by someone not signed in, or not visible to the viewer is counted at
 * INFO and ignored: the answer is the public graph, never an error.
 */
@Component
public class ZoneScopedGraphQuery {

    private static final Observer observer = Observer.forClass(ZoneScopedGraphQuery.class);

    /** Written by the app's NaturalistHeaderInterceptor (same literal, by convention). */
    private static final String CURRENT_NATURALIST_ATTRIBUTE = "naturalist.currentNaturalistName";

    private final JournalQuery journalQuery;
    private final ZoneQuery zoneQuery;
    private final RelationshipGraph graph;
    private final EntityRefLinker linker;

    ZoneScopedGraphQuery(JournalQuery journalQuery, ZoneQuery zoneQuery, RelationshipGraph graph,
                         EntityRefLinker linker) {
        this.journalQuery = Objects.requireNonNull(journalQuery, "journalQuery");
        this.zoneQuery = Objects.requireNonNull(zoneQuery, "zoneQuery");
        this.graph = Objects.requireNonNull(graph, "graph");
        this.linker = Objects.requireNonNull(linker, "linker");
    }

    /** {@code view} scoped to {@code zone} for the request's viewer, or {@code view} itself when it does not apply. */
    public GraphView scoped(GraphView view, @Nullable ZoneId zone, HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("scoped");
        methodObserver.arguments(i -> i
                .notNull(view, "view")
                .notNull(request, "request"))
                .throwWhenInvalid();
        // a caller's bad or stale link, or a link followed by someone who may not use it: expected, and ignored
        if (methodObserver.arguments(i -> i.entityIdOrNull(zone, "zone")).observe(Level.INFO).isNotValid()) {
            return view;
        }
        if (zone == null) {
            return view;
        }
        Object slug = request.getAttribute(CURRENT_NATURALIST_ATTRIBUTE);
        Optional<NaturalistName> viewer = slug instanceof String s && !s.isBlank()
                ? Optional.of(NaturalistName.of(s)) : Optional.empty();
        if (methodObserver.state(i -> i.isPresent(viewer, "signedIn")).observe(Level.INFO).isNotValid()) {
            return view;
        }
        // the principal's name is our own code's value; one that breaks its rules is counted, and the home page
        // answers the public graph rather than an error
        if (methodObserver.state(i -> i.entityName(viewer.get(), "viewer")).observe(Level.WARN).isNotValid()) {
            return view;
        }
        Optional<ZoneInfo> found = visibleZone(methodObserver, viewer.get(), zone);
        if (found.isEmpty()) {
            return view;
        }
        ZoneSightings seen;
        try {
            seen = journalQuery.sightings().inZone(viewer.get(), zone);
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("zoneSightingsLookup", unavailable, Handling.SWALLOWED);
            return view;
        }
        if (methodObserver.state(i -> i
                .notNull(seen, "zoneSightings")
                .whenNotNull(seen, s -> s
                        .notNull(seen.participants(), "participants")
                        .notNull(seen.pairs(), "pairs")))
                .observe(Level.WARN)
                .isNotValid()) {
            return view;
        }
        ZoneSightings usable = ZoneOverlay.usable(seen);
        Set<EntityRef> partners = ZoneOverlay.partnersOf(view, usable);
        Map<EntityRef, NodeSummary> described = partners.isEmpty() ? Map.of() : graph.describe(partners);
        GraphView.Zone scope = new GraphView.Zone(String.valueOf(NamedValues.value(zone)),
                String.valueOf(NamedValues.value(found.get().name())));
        return ZoneOverlay.apply(view, scope, usable, described, linker);
    }

    /**
     * The zone, when the viewer can see it; otherwise empty, counted at INFO. A stored zone that breaks its rules is
     * counted at WARN and treated the same; a lookup that fails is counted and swallowed.
     */
    private Optional<ZoneInfo> visibleZone(MethodObserver methodObserver, NaturalistName viewer, ZoneId zone) {
        Optional<ZoneInfo> found;
        try {
            found = zoneQuery.info().getByName(zone);
        } catch (RuntimeException unavailable) {
            methodObserver.noticeError("zoneLookup", unavailable, Handling.SWALLOWED);
            return Optional.empty();
        }
        Optional<ZoneInfo> usable = found
                .filter(methodObserver.validState(Level.WARN, (s, info) -> s.namedEntity(info, "zoneInfo")));
        boolean visible = usable.filter(info -> info.visibleTo(viewer)).isPresent();
        if (methodObserver.state(i -> i.isTrue(visible, "zoneVisible")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        return usable;
    }
}
