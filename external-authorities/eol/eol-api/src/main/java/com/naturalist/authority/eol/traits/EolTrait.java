package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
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
 * Collections are copied unmodifiable on construction, and a null collection becomes empty. A null element is
 * kept, for {@link #invariants()} to count.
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
        compilers = copyOf(compilers);
        contributors = copyOf(contributors);
        determinedBy = copyOf(determinedBy);
        metadata = metadata == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(metadata));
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

    /** True when every term in {@code terms} is a valid URI (and none is null). */
    private static boolean validTerms(Collection<EolTermUri> terms) {
        return terms.stream().allMatch(term -> term != null && term.isValid());
    }

    private static <T> Set<T> copyOf(@Nullable Set<T> set) {
        return set == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(set));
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
                .isTrue(validTerms(compilers), "compilers")
                .isTrue(validTerms(contributors), "contributors")
                .isTrue(validTerms(determinedBy), "determinedBy")
                .entityNameCollection(metadata, "metadata");
    }
}
