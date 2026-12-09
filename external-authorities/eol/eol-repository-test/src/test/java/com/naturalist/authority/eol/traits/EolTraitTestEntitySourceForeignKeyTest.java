package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A trait whose resource or predicate term is not in the files is refused. */
class EolTraitTestEntitySourceForeignKeyTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static EolTrait trait(EolResourceName resource, EolTermUri predicate) {
        return new EolTrait(
                EolTraitName.fromTraitPk("R999-PK999999991"),
                TestEolTraitIdentifiers.Pages.ApisMellifera,
                resource,
                predicate,
                EolTraitValue.Literal.of("orphan"),
                null, null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), Set.of(), List.of());
    }

    @Test
    void insertingATraitWhoseResourceIsNotCatalogued_isRefused() {
        EolTraitTestEntitySource source = nte.getNamed(EolTraitTestEntitySource.class);
        EolTrait orphan = trait(TestEolTraitIdentifiers.Resources.NotFound.name,
                TestEolTraitIdentifiers.Terms.Habitat.uri);

        assertThatThrownBy(() -> source.insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("resource");
    }

    @Test
    void insertingATraitWhosePredicateIsNotATerm_isRefused() {
        EolTraitTestEntitySource source = nte.getNamed(EolTraitTestEntitySource.class);
        EolTrait orphan = trait(TestEolTraitIdentifiers.Resources.PaleobiologyDatabase.name,
                TestEolTraitIdentifiers.Terms.NotFound.uri);

        assertThatThrownBy(() -> source.insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("predicate");
    }

    @Test
    void insertingATraitWhosePredicateIsMalformed_isRefusedByTheTraitNotTheLookup() {
        EolTraitTestEntitySource source = nte.getNamed(EolTraitTestEntitySource.class);
        EolTrait malformed = trait(TestEolTraitIdentifiers.Resources.PaleobiologyDatabase.name,
                EolTermUri.of("not a uri"));

        assertThatThrownBy(() -> source.insert(malformed))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("entity.predicate")
                .hasMessageNotContaining("forUri");
    }
}
