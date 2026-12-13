package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The EOL {@link ExternalAuthority}, answered from our own import of EOL's Dynamic Hierarchy through
 * {@link EolHierarchyQuery}.
 *
 * <p>{@link #lookup} reads a catalogue slug as a name ({@code apis-mellifera} is "apis mellifera") and cites the EOL
 * page {@link EolHierarchyQuery.TaxonQuery#pageFor} finds for it; a name with no page, or a homonym, cites nothing.
 *
 * <p>{@link #fetchContent} answers with what the hierarchy knows about the page's taxon: its name, its rank and its
 * lineage from Life. It is the only source description generation is given, so it holds facts and nothing else.
 */
@DomainService
@ResilienceExempt(reason = "reads our own Postgres import of EOL's Dynamic Hierarchy; makes no network call")
class EolHierarchyAuthority implements ExternalAuthority {

    private static final Observer observer = Observer.forClass(EolHierarchyAuthority.class);

    private final EolHierarchyQuery query;

    EolHierarchyAuthority(EolHierarchyQuery query) {
        Objects.requireNonNull(query, "query");
        this.query = query;
    }

    @Override
    public AuthoritySource source() {
        return Eol.SOURCE;
    }

    @Override
    public Set<AuthorityReference> lookup(EntityName subject) {
        observer.arguments("lookup", i -> i
                .entityName(subject, "subject"))
                .throwWhenInvalid();
        EolSearchName name = EolSearchName.of(NamedValues.value(subject).replace('-', ' '));
        return query.taxa().pageFor(name)
                .map(pageId -> Set.of(new AuthorityReference(Eol.SOURCE, Eol.deepLink(pageId))))
                .orElse(Set.of());
    }

    @Override
    public AuthorityContent fetchContent(AuthorityReference ref) {
        MethodObserver methodObserver = observer.forMethod("fetchContent");
        methodObserver.arguments(i -> i
                .valueObject(ref, "ref"))
                .throwWhenInvalid();
        Optional<EolPageId> pageId = Eol.pageIdOf(ref.url());
        methodObserver.state(s -> s
                .isPresent(pageId, "eolPage"))
                .throwWhenInvalid();
        Optional<EolLineage> lineage = query.taxa().lineage(pageId.get());
        methodObserver.state(s -> s
                .isPresent(lineage, "pageFound"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .readModel(lineage.get(), "lineage"))
                .throwWhenInvalid();
        return new AuthorityContent(ref, describe(pageId.get(), lineage.get()));
    }

    /** The facts the hierarchy holds about a page's taxon, as plain sentences. */
    private static String describe(EolPageId pageId, EolLineage lineage) {
        EolLineage.Step taxon = lineage.steps().getLast();
        String rank = taxon.rank() != null ? NamedValues.value(taxon.rank()) : "unranked taxon";
        String path = lineage.steps().stream()
                .map(EolLineage.Step::canonicalName)
                .collect(Collectors.joining(" > "));
        return taxon.canonicalName() + " is a " + rank + " in the Encyclopedia of Life's Dynamic Hierarchy (EOL page "
                + NamedValues.value(pageId) + ").\nIts lineage, from Life down: " + path + ".";
    }
}
