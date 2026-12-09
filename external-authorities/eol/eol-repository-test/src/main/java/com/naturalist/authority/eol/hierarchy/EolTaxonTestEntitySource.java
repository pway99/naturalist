package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public class EolTaxonTestEntitySource extends TestEntitySource<EolTaxonName, EolTaxon> {

    /**
     * False while the file loads. The framework resolves a foreign key through {@code NaturalistDatabase#getNamed},
     * which has not registered this source until its constructor returns, so a self-referencing key declared during
     * the load would construct the source again without end. The same check, that every parent is in the file,
     * is made once the file has loaded; from then on the declared constraint guards each insert and update.
     */
    private boolean loaded;

    private static final Observer observer = Observer.forClass(EolTaxonTestEntitySource.class);

    public EolTaxonTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-taxa.json");
        Set<EolTaxonName> names = entityStream().map(EolTaxon::name).collect(Collectors.toSet());
        boolean everyParentDefined = entityStream()
                .map(EolTaxon::parent)
                .allMatch(parent -> parent == null || names.contains(parent));
        observer.state("constructor", i -> i
                .isTrue(everyParentDefined, "everyParentDefined"))
                .throwWhenInvalid();
        loaded = true;
    }

    @Override
    protected List<UniqueConstraint<EolTaxon>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "pageId";
            }

            @Override
            public Function<EolTaxon, ?> valueFunction() {
                return EolTaxon::pageId;
            }
        });
    }

    @Override
    protected List<ForeignKeyConstraint<EolTaxon, ?>> foreignKeyConstraints() {
        if (!loaded) {
            return List.of();
        }
        return List.of(ForeignKeyConstraint.of(
                "parent",
                EolTaxon::parent,
                EolTaxonTestEntitySource.class));
    }
}
