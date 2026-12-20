package com.naturalist.library;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

/**
 * Flat persistence view of {@link GlossaryTerm} — a slug-identified {@code NamedEntity} with no
 * owned value objects, so it maps one-to-one onto a single {@code glossary_term} row. {@code name}
 * is the slug, {@code term} the display form, {@code definition} the body, and {@code example} an
 * optional usage sentence (nullable). Fields are camelCase; MyBatis translates snake_case across.
 */
@DboSchema(table = "glossary_term", primaryKey = "id", unique = {"name"}, entity = GlossaryTerm.class)
final class GlossaryTermDbo implements Dbo {
    private static final Observer observer = Observer.forClass(GlossaryTermDbo.class);

    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String term;
    String definition;
    String example;       // nullable — not every term carries a usage example

    static GlossaryTermDbo from(GlossaryTerm term) {
        observer.arguments("from", i -> i
                .namedEntity(term, "term"))
                .throwWhenInvalid();
        GlossaryTermDbo d = new GlossaryTermDbo();
        d.name = NamedValues.value(term.name());
        d.term = term.term();
        d.definition = term.definition();
        d.example = term.example();
        return d;
    }

    GlossaryTerm toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new GlossaryTerm(
                GlossaryTermName.of(name),
                term,
                definition,
                example);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .notBlank(term, "term")
                .maxLength(term, 128, "term")
                .notBlank(definition, "definition");
    }
}
