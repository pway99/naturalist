package com.naturalist.clades;

import com.naturalist.clades.CladeEntityCollections.InfoCollection;
import com.naturalist.clades.CladeEntityCollections.ReferenceCollection;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.Level;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Assembles {@link Clade} aggregates from clade infos already read, with one batched read of their references,
 * however many clades there are.
 */
class CladeFactory {

    private static final Observer observer = Observer.forClass(CladeFactory.class);

    private final CladeQuery.ReferenceQuery referenceQuery;

    CladeFactory(CladeQuery.ReferenceQuery referenceQuery) {
        this.referenceQuery = Objects.requireNonNull(referenceQuery, "referenceQuery");
    }

    /**
     * Each of {@code infos} with its references; a clade with none gets an empty set. A missing info was counted and left
     * out by the collection; an info whose name is invalid is counted, kept with no references, and handed on for its consumer to judge.
     */
    List<Clade> assemble(InfoCollection infos) {
        MethodObserver methodObserver = observer.forMethod("assemble");
        if (methodObserver.arguments(i -> i
                .notNull(infos, "infos"))
                .observe(Level.WARN)
                .isNotValid() || infos.isEmpty()) {
            return List.of();
        }
        Set<CladeName> names = infos.stream()
                .map(CladeInfo::name)
                .filter(methodObserver.validState(Level.WARN, (s, name) -> s.entityName(name, "name")))
                .collect(Collectors.toSet());
        ReferenceCollection references = names.isEmpty()
                ? ReferenceCollection.empty()
                : referenceQuery.forCladeNames(names);
        return infos.stream()
                .map(info -> Clade.of(info, references.forClade(info.name())))
                .toList();
    }
}
