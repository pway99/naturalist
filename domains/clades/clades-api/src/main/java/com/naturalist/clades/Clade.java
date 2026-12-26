package com.naturalist.clades;

import com.naturalist.authority.CitationName;
import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.only;

/**
 * A clade with everything that recognises it: its {@link CladeInfo} and its {@link CladeReference}s. The consistency
 * boundary of the clades domain, read through {@link CladeQuery} and written whole through {@link CladeCommand#save}.
 * <p>
 * It holds the rules that span its two entities: every reference belongs to this clade, no citation is named twice,
 * and a clade EOL's tree does not have ({@link CladeInfo.BetweenRungs}) carries at least one reference, since a
 * student sees it flagged and needs a source to read.
 */
public record Clade(
        CladeInfo info,
        Set<CladeReference> references
) implements Aggregate {

    private static final Observer observer = Observer.forClass(Clade.class);

    public static Clade of(CladeInfo info, Set<CladeReference> references) {
        return new Clade(info, references);
    }

    /**
     * {@code info} recognised by {@code citations}, each as a new reference. A bad citation refuses them all: a clade
     * without it would look complete and be saved.
     */
    public static Clade citing(CladeInfo info, Set<CitationName> citations) {
        // only the name is read here; the clade's invariants() judge the rest of info
        observer.arguments("citing", i -> i
                .namedEntity(info, "info", only(CladeInfo::name))
                .entityNameCollection(citations, "citations"))
                .throwWhenInvalid();
        return new Clade(info, citations.stream()
                .map(citation -> CladeReference.of(info.name(), citation))
                .collect(Collectors.toUnmodifiableSet()));
    }

    public Clade withInfo(CladeInfo value) {
        return new Clade(value, references);
    }

    public Clade withReferences(Set<CladeReference> value) {
        return new Clade(info, value);
    }

    public CladeName name() {
        // reads one part of info: refuse only what would break here; its full rules are in invariants()
        observer.state("name", s -> s
                .notNull(info, "info"))
                .throwWhenInvalid();
        return info.name();
    }

    /** The citations this clade's references name. */
    public Set<CitationName> citations() {
        // reads one part of each reference: refuse only what would break here; their full rules are in invariants()
        observer.state("citations", s -> s
                .notNull(references, "references"))
                .throwWhenInvalid();
        return references.stream()
                .filter(Objects::nonNull)
                .map(CladeReference::citation).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(info, "info")
                .observableCollection(references, "references")
                .whenNotNull(references, r -> r
                        .isTrue(distinctCitations(), "distinctCitations")
                        .isTrue(referencesBelongToClade(), "referencesBelongToClade")
                        .isTrue(betweenRungsHasReference(), "betweenRungsHasReference"));
    }

    // The rules across the clade's parts. A null reference is left to the references' own rule.

    /** No citation is named twice. */
    private boolean distinctCitations() {
        Set<CitationName> seen = new HashSet<>();
        return references.stream()
                .filter(Objects::nonNull)
                .allMatch(reference -> seen.add(reference.citation()));
    }

    /** Every reference names this clade. */
    private boolean referencesBelongToClade() {
        return info == null || references.stream()
                .filter(Objects::nonNull)
                .allMatch(reference -> Objects.equals(info.name(), reference.clade()));
    }

    /** A clade EOL's tree does not have carries at least one reference. */
    private boolean betweenRungsHasReference() {
        return info == null || !info.isBetweenRungs() || references.stream().anyMatch(Objects::nonNull);
    }
}
