package com.naturalist.library;

import com.naturalist.test.context.TestGraph;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;

/**
 * Pre-wired, in-memory read and write surface for the library bounded context, for other domains'
 * tests and external adapters. A facade over one {@link TestGraph} per {@link #create} call: the
 * wiring lives once, in library-core's {@code LibraryTestContextInternal} and the graph's reflection over
 * the {@code @DomainService} and {@code @MockDomainService} classes, and each accessor hands out what the
 * graph builds, already traced.
 *
 * <p>Not a JUnit extension — consumers needing per-method reset wrap a {@code NaturalistTestExtension}
 * alongside this context.
 */
public class LibraryTestContext {

    private static final Observer observer = Observer.forClass(LibraryTestContext.class);

    private final TestGraph graph;

    private LibraryTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
    }

    public static LibraryTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i.notNull(db, "db")).throwWhenInvalid();
        return new LibraryTestContext(db);
    }

    public ConceptQuery conceptQuery() {
        return graph.get(ConceptQuery.class);
    }

    public GlossaryTermQuery glossaryTermQuery() {
        return graph.get(GlossaryTermQuery.class);
    }

    public CitationQuery citationQuery() {
        return graph.get(CitationQuery.class);
    }

    public CitationAssociationQuery citationAssociationQuery() {
        return graph.get(CitationAssociationQuery.class);
    }

    public ReferenceSiteQuery referenceSiteQuery() {
        return graph.get(ReferenceSiteQuery.class);
    }

    public LibraryCommand libraryCommand() {
        return graph.get(LibraryCommand.class);
    }
}
