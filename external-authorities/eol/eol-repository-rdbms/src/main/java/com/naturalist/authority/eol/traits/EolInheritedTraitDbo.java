package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Row of {@code eol_traits.inferred}: page {@code page_id} inherits record {@code trait_id}. The record is stored as
 * its numeric id; the DBO carries its slug in {@link #traitPk} for the mapper's join (read) and lookup (write). The
 * link's name is never stored: it is its parts, derived on read.
 */
@DboSchema(table = "inferred", primaryKey = "page_id, trait_id",
        foreignKeys = @Fk(columns = "trait_id", references = "trait(id)"),
        entity = EolInheritedTrait.class)
final class EolInheritedTraitDbo implements Dbo {
    Long pageId;
    String traitPk;            // join projection (read) / lookup key (write); stored as trait_id

    private static final Observer observer = Observer.forClass(EolInheritedTraitDbo.class);

    static EolInheritedTraitDbo from(EolInheritedTrait link) {
        observer.arguments("from", i -> i
                .namedEntity(link, "link"))
                .throwWhenInvalid();
        EolInheritedTraitDbo d = new EolInheritedTraitDbo();
        d.pageId = Long.valueOf(NamedValues.value(link.page()));
        d.traitPk = NamedValues.value(link.trait());
        return d;
    }

    EolInheritedTrait toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EolInheritedTrait(
                EolInheritedTraitName.of(pageId + "-" + traitPk),
                pageId == null ? null : EolPageId.of(String.valueOf(pageId)),
                traitPk == null ? null : EolTraitName.of(traitPk));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .atLeast(pageId, 1L, "pageId")
                .kebabFormat(traitPk, "traitPk")
                .maxLength(traitPk, 32, "traitPk");
    }
}
