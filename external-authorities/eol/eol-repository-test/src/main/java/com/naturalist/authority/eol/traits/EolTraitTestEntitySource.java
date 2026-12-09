package com.naturalist.authority.eol.traits;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import org.jspecify.annotations.Nullable;

import java.util.List;

public class EolTraitTestEntitySource extends TestEntitySource<EolTraitName, EolTrait> {

    public EolTraitTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-traits.json");
    }

    @Override
    protected List<ForeignKeyConstraint<EolTrait, ?>> foreignKeyConstraints() {
        return List.of(
                ForeignKeyConstraint.of(
                        "resource",
                        EolTrait::resource,
                        EolTraitResourceTestEntitySource.class),
                ForeignKeyConstraint.of(
                        "predicate",
                        trait -> predicateTerm(trait.predicate()),
                        EolTermTestEntitySource.class));
    }

    /**
     * The predicate's term name, or none for a null or malformed predicate: the record's own invariants report
     * that, so the lookup hands it on rather than throwing (Pat, 2026-12-09).
     */
    private static @Nullable EolTermName predicateTerm(@Nullable EolTermUri predicate) {
        return predicate != null && predicate.isValid() ? EolTermName.forUri(predicate) : null;
    }
}
