package com.naturalist.clades;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.ddd.NamedValues;

import java.util.List;
import java.util.function.Function;

/**
 * The citations recognising the curated clades. Each reference belongs to a clade ({@code clade → CladeInfo}, the
 * foreign key the rdbms adapter enforces too) and names a clade's citation once. The citation is library's, another
 * domain's, so it has no foreign key.
 */
public class CladeReferenceTestEntitySource extends TestEntitySource<CladeReferenceId, CladeReference> {

    public CladeReferenceTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("clades/clade-references.json");
    }

    @Override
    protected List<ForeignKeyConstraint<CladeReference, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of("clade", CladeReference::clade, CladeInfoTestEntitySource.class));
    }

    @Override
    protected List<UniqueConstraint<CladeReference>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "clade+citation";
            }

            @Override
            public Function<CladeReference, ?> valueFunction() {
                return reference -> NamedValues.value(reference.clade()) + ":" + NamedValues.value(reference.citation());
            }
        });
    }
}
