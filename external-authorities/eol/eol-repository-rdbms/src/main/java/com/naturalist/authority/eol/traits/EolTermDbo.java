package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Row of {@code eol_traits.term}. The term's parents live in {@code term_parent}; the DBO carries their URIs in
 * {@link #parents}, aggregated by the mapper's select (read) and resolved to ids by its insert (write).
 */
@DboSchema(table = "term", primaryKey = "id", unique = {"slug", "uri"}, entity = EolTerm.class)
final class EolTermDbo implements Dbo {
    Integer id;                // numeric identity anchor (INT IDENTITY); null before insert.
    String slug;               // the name, t- and 20 hex
    String uri;
    String label;
    String kind;
    String parents;            // read projection: the parents' URIs, aggregated (EolTraitLists)
    List<String> parentUris;   // write: the parents' URIs

    private static final Observer observer = Observer.forClass(EolTermDbo.class);

    static EolTermDbo from(EolTerm t) {
        observer.arguments("from", i -> i
                .namedEntity(t, "t"))
                .throwWhenInvalid();
        EolTermDbo d = new EolTermDbo();
        d.slug = NamedValues.value(t.name());
        d.uri = NamedValues.value(t.uri());
        d.label = t.label();
        d.kind = t.kind() == null ? null : t.kind().name();
        d.parentUris = t.parents().stream().map(EolTermUri::value).toList();
        return d;
    }

    EolTerm toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        Set<EolTermUri> parentSet = new LinkedHashSet<>();
        EolTraitLists.split(parents).forEach(parent -> parentSet.add(EolTermUri.of(parent)));
        return new EolTerm(
                EolTermName.of(slug),
                EolTermUri.of(uri),
                label,
                Enums.named(EolTerm.Kind.class, kind),
                parentSet);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(slug, "slug")
                .maxLength(slug, 24, "slug")
                .notBlank(uri, "uri")
                .maxLength(uri, EolTermUri.MAX_LENGTH, "uri")
                .enumValue(kind, EolTerm.Kind.class, "kind");
    }
}
