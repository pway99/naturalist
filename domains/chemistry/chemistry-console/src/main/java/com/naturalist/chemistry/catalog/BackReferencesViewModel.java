package com.naturalist.chemistry.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Renderer-friendly projection of {@code Catalog.findReferencesTo(target)} —
 * the inverse-direction "Found in:" panel on a chemistry detail page (M8).
 * <p>
 * Refs are grouped by {@link DomainId} in the order the catalog returned
 * them; {@link EntityRef}s the supplied {@link EntityRefLinker} cannot
 * resolve to a URL are dropped from the visible output rather than
 * rendered as dead anchors.
 */
public record BackReferencesViewModel(List<Group> groups) {

    private static final Observer observer = Observer.forClass(BackReferencesViewModel.class);

    public boolean isEmpty() {
        return groups.isEmpty();
    }

    public static BackReferencesViewModel from(Map<DomainId, List<EntityRef>> grouped, EntityRefLinker linker) {
        // a read-side assembler answers what it can: a missing argument is counted and answered as no references
        MethodObserver methodObserver = observer.forMethod("from");
        if (methodObserver.arguments(i -> i
                .notNull(grouped, "grouped")
                .notNull(linker, "linker"))
                .observe(Level.WARN)
                .isNotValid()) {
            return new BackReferencesViewModel(List.of());
        }
        // a group with no domain or no ref list is counted and left out
        List<Map.Entry<DomainId, List<EntityRef>>> valid = grouped.entrySet().stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, entry) -> i
                        .valueObject(entry.getKey(), "domain")
                        .notNull(entry.getValue(), "refs")))
                .toList();
        List<Group> built = new ArrayList<>(valid.size());
        for (Map.Entry<DomainId, List<EntityRef>> entry : valid) {
            List<Link> links = new ArrayList<>();
            // a bad ref is counted and left out, and the group's others are listed
            List<EntityRef> refs = entry.getValue().stream()
                    .filter(methodObserver.validArguments(Level.WARN, (i, ref) -> i.valueObject(ref, "ref")))
                    .toList();
            for (EntityRef ref : refs) {
                String url = linker.linkFor(ref);
                if (url == null) {
                    continue;
                }
                links.add(new Link(NamedValues.value(ref.name()), url));
            }
            if (!links.isEmpty()) {
                built.add(new Group(displayNameFor(entry.getKey()), List.copyOf(links)));
            }
        }
        return new BackReferencesViewModel(List.copyOf(built));
    }

    private static String displayNameFor(DomainId domain) {
        return DISPLAY_NAMES.getOrDefault(domain.value(), domain.value());
    }

    private static final Map<String, String> DISPLAY_NAMES = Map.of(
            "plants", "Plants",
            "insects", "Insects",
            "chemistry", "Chemistry"
    );

    public record Group(String domainDisplayName, List<Link> links) {
    }

    public record Link(String label, String url) {
    }
}
