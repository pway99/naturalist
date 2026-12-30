package com.naturalist.library;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.function.Function;

public class CitationAssociationTestEntitySource
        extends TestEntitySource<CitationAssociationId, CitationAssociation> {

    private static final Observer observer = Observer.forClass(CitationAssociationTestEntitySource.class);

    /**
     * Resolves the cross-domain subject ref both ways for
     * {@link CitationAssociationJson}. This is the mock stack's wiring point — the
     * single place library's in-memory data names its subject domains, and the one
     * list to extend when another domain becomes citable.
     *
     * <p>Mirrors the app, where {@code CompositeEntityRefResolver} composes the same
     * domains from Spring-discovered {@code @DomainService} beans.
     */
    private static final EntityRefResolver SUBJECT_RESOLVER =
            new CompositeEntityRefResolverMock(List.of(
                    new InsectsEntityRefResolverMock(),
                    new PlantsEntityRefResolverMock(),
                    new VertebratesEntityRefResolverMock()));

    public CitationAssociationTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("library/citation-associations.json",
                json -> CitationAssociationJson.parseAll(json, SUBJECT_RESOLVER));
    }

    @Override
    protected List<UniqueConstraint<CitationAssociation>> uniqueConstraints() {
        return List.of(
                new UniqueConstraint<>() {
                    @Override
                    public String name() {
                        return "citationName+subject";
                    }

                    @Override
                    public Function<CitationAssociation, ?> valueFunction() {
                        // the typed subject, not its slug: one name at two ranks is two subjects
                        return a -> List.of(a.citationName(), a.subject());
                    }
                });
    }

    /**
     * Enables {@code save()} to reconcile a unique-constraint match on
     * {@code citationName+subject}: the existing row's id is retained, the
     * caller-supplied (typically freshly-minted) id is discarded.
     */
    @Override
    protected CitationAssociation withKey(CitationAssociation association, CitationAssociationId key) {
        observer.arguments("withKey", i -> i
                .namedEntity(association, "association")
                .entityId(key, "key"))
                .throwWhenInvalid();
        return new CitationAssociation(key, association.citationName(), association.subject(), association.note());
    }

    @Override
    protected Object writable(CitationAssociation entity) {
        observer.arguments("writable", i -> i
                .namedEntity(entity, "entity"))
                .throwWhenInvalid();
        return CitationAssociationJson.fromEntity(entity, SUBJECT_RESOLVER);
    }

    @Override
    protected Class<?> writableClass() {
        return CitationAssociationJson.class;
    }
}
