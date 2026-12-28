package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One TraitBank record: a fact a source dataset ({@code resource}) states about an EOL page, as a {@code predicate}
 * and a {@code value}. {@code scientificName} is the source's own name for the subject; {@code source} is the
 * source's own link (usually a URL, sometimes free text). {@code compilers}, {@code contributors} and
 * {@code determinedBy} are people, as terms whose URI is usually an ORCID. {@code metadata} names the record's
 * extra facts, references above all.
 * <p>
 * Collections are copied unmodifiable on construction, and a null collection becomes empty, counted at WARN. A null
 * element is kept, for {@link #invariants()} to count.
 */
public record EolTrait(
        EolTraitName name,
        EolPageId page,
        EolResourceName resource,
        EolTermUri predicate,
        EolTraitValue value,
        @Nullable String scientificName,
        @Nullable String source,
        @Nullable String citation,
        @Nullable String method,
        @Nullable String remarks,
        @Nullable String sampleSize,
        @Nullable EolTermUri sex,
        @Nullable EolTermUri lifeStage,
        @Nullable EolTermUri statisticalMethod,
        Set<EolTermUri> compilers,
        Set<EolTermUri> contributors,
        Set<EolTermUri> determinedBy,
        List<EolMetadataName> metadata
) implements NamedEntity<EolTraitName> {

    private static final Observer observer = Observer.forClass(EolTrait.class);

    public EolTrait {
        MethodObserver methodObserver = observer.forMethod("constructor");
        compilers = copyOf(methodObserver, compilers, "compilers");
        contributors = copyOf(methodObserver, contributors, "contributors");
        determinedBy = copyOf(methodObserver, determinedBy, "determinedBy");
        List<EolMetadataName> given = metadata;
        metadata = methodObserver.arguments(i -> i
                .notNull(given, "metadata"))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableList(new ArrayList<>(given)))
                .otherwise(List::of);
    }

    /** EOL's {@code eol_pk} for this record, as its record links spell it. */
    public String traitPk() {
        observer.state("traitPk", s -> s
                .notNull(name, "name"))
                .throwWhenInvalid();
        return name.traitPk();
    }

    /**
     * The terms a reader needs to show this record beside its predicate: its value's term or units, and its sex, life
     * stage and statistical method. The people (compilers and the rest) are left out, since a page names them by
     * their URI.
     */
    public Set<EolTermUri> termsUsed() {
        Set<EolTermUri> used = new LinkedHashSet<>();
        switch (value) {
            case EolTraitValue.TermValue term -> addIfPresent(used, term.term());
            case EolTraitValue.Measurement measurement -> addIfPresent(used, measurement.units());
            case null, default -> {
            }
        }
        addIfPresent(used, sex);
        addIfPresent(used, lifeStage);
        addIfPresent(used, statisticalMethod);
        return Collections.unmodifiableSet(used);
    }

    private static void addIfPresent(Set<EolTermUri> terms, @Nullable EolTermUri term) {
        if (term != null) {
            terms.add(term);
        }
    }

    /** An unmodifiable copy; a missing set is counted at WARN and read as empty. */
    private static <T> Set<T> copyOf(MethodObserver methodObserver, @Nullable Set<T> set, String name) {
        return methodObserver.arguments(i -> i
                .notNull(set, name))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableSet(new LinkedHashSet<>(set)))
                .otherwise(Set::of);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValue(page, "page")
                .entityName(resource, "resource")
                .namedValue(predicate, "predicate")
                .valueObject(value, "value")
                .namedValueOrNull(sex, "sex")
                .namedValueOrNull(lifeStage, "lifeStage")
                .namedValueOrNull(statisticalMethod, "statisticalMethod")
                .namedValueCollection(compilers, "compilers")
                .namedValueCollection(contributors, "contributors")
                .namedValueCollection(determinedBy, "determinedBy")
                .entityNameCollection(metadata, "metadata");
    }
}
