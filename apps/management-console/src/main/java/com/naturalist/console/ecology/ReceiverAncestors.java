package com.naturalist.console.ecology;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The walk up a domain's ladder that each {@code SharedPhotoReceiver}'s {@code ancestors} ends with, once its batched
 * reads are in: {@code parents} maps each rank read to its parent's name, and {@code catalogued} holds the ranks those
 * reads found. A subject's ancestors are its parent, its parent's parent and so on, nearest first, stopping at the first
 * one the catalogue does not hold.
 */
final class ReceiverAncestors {

    private static final Observer observer = Observer.forClass(ReceiverAncestors.class);

    private final Map<EntityName, EntityName> parents = new HashMap<>();
    private final Set<EntityName> catalogued;

    ReceiverAncestors(Set<EntityName> catalogued) {
        MethodObserver methodObserver = observer.forMethod("constructor");
        methodObserver.arguments(i -> i
                .notNull(catalogued, "catalogued"))
                .throwWhenInvalid();
        // a name that breaks its own rules is counted and left out: a walk stops there, as at an uncatalogued rank
        this.catalogued = catalogued.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, name) -> i.entityName(name, "cataloguedName")))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Records that {@code child}'s parent is {@code parent}. A missing child, or a name that breaks its own rules, is
     * counted, and records nothing.
     */
    void parent(EntityName child, EntityName parent) {
        // a parent is optional (a rank the catalogue lists no parent for); a child never is
        if (observer.arguments("parent", i -> i
                .entityName(child, "child")
                .entityNameOrNull(parent, "parent"))
                .observe(Level.WARN)
                .isNotValid()) {
            return;
        }
        if (parent != null) {
            parents.put(child, parent);
        }
    }

    /** Each subject's catalogued ancestors, nearest first, as references in {@code domain}. */
    Map<EntityRef, List<EntityRef>> of(DomainId domain, Set<EntityRef> subjects) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .valueObject(domain, "domain")
                .notNull(subjects, "subjects"))
                .throwWhenInvalid();
        Map<EntityRef, List<EntityRef>> answer = new LinkedHashMap<>();
        // a subject that breaks its own rules is counted and left out, and the others are answered
        subjects.stream().filter(methodObserver.validArguments(Level.WARN, (i, subject) -> i
                .valueObject(subject, "subject"))).forEach(subject -> {
            List<EntityRef> ancestors = new ArrayList<>();
            EntityName parent = parents.get(subject.name());
            while (parent != null && catalogued.contains(parent) && ancestors.size() < parents.size()) {
                ancestors.add(new EntityRef(domain, parent));
                parent = parents.get(parent);
            }
            answer.put(subject, List.copyOf(ancestors));
        });
        return answer;
    }
}
