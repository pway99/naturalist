package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;

import java.util.Optional;
import java.util.Set;

import static com.naturalist.observability.Rules.except;

/**
 * The EOL {@link ExternalAuthority}, answered from our own import of EOL's Dynamic Hierarchy through
 * {@link EolHierarchyQuery}.
 *
 * <p>{@link #lookup} reads a catalogue slug as a name ({@code apis-mellifera} is "apis mellifera") and cites the EOL
 * page {@link EolHierarchyQuery.TaxonQuery#pageFor} finds for it; a name with no page, or a homonym, cites nothing.
 *
 * <p>{@link #fetchContent} answers with {@link EolRankSource}'s source text for the page's taxon (its name, rank, lineage,
 * child count and TraitBank facts) and the citation of every fact it states. It is the only source description
 * generation is given, so it holds facts and nothing else.
 */
@DomainService
@ResilienceExempt(reason = "reads our own Postgres import of EOL's Dynamic Hierarchy; makes no network call")
class EolHierarchyAuthority implements ExternalAuthority {

    private static final Observer observer = Observer.forClass(EolHierarchyAuthority.class);

    private final EolHierarchyQuery query;
    private final EolRankSource rankSource;

    EolHierarchyAuthority(EolHierarchyQuery query, EolRankSource rankSource) {
        this.query = query;
        this.rankSource = rankSource;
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
        Optional<EolRankFacts> facts = rankSource.factsFor(pageId.get());
        methodObserver.state(s -> s
                .isPresent(facts, "pageFound"))
                .throwWhenInvalid();
        // a citation that breaks its rules is handed on: whoever cites it checks it, and the content stands without it
        methodObserver.state(s -> s
                .valueObject(facts.get(), "facts", except(EolRankFacts::citations))
                .notNull(facts.get(), EolRankFacts::citations, "facts.citations"))
                .throwWhenInvalid();
        return new AuthorityContent(ref, facts.get().text(), facts.get().citations());
    }
}
