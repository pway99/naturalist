package com.naturalist.chemistry.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRelations;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.compound.Compound;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.compound.CompoundQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The chemistry domain's share of the cross-domain relationship graph. It owns no links: the compounds are
 * reached from the plants and insects that make or store them. It describes its compounds, so a compound
 * node carries its common name, formula and way back to the chemistry page.
 */
@DomainService
@ResilienceExempt(reason = "RelationshipGraph wraps each call to this provider in the catalog.fanout timeout and breaker, so the provider injects nothing (the caller-side shape of EntityReferences).")
public class ChemistryRelations implements EntityRelations {

    private static final Observer observer = Observer.forClass(ChemistryRelations.class);

    private static final DomainId CHEMISTRY = new ChemistryDomain();
    private static final String KIND = "compound";

    private final CompoundQuery.CompoundEntityQuery compounds;

    public ChemistryRelations(CompoundQuery.CompoundEntityQuery compounds) {
        Objects.requireNonNull(compounds, "compounds");
        this.compounds = compounds;
    }

    @Override
    public DomainId domain() {
        return CHEMISTRY;
    }

    @Override
    public Optional<EntityRef> resolve(String slug) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        // a slug typed into a URL is not always a name: counted, and answered as no such compound
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        CompoundName name = CompoundName.of(slug);
        if (methodObserver.state(s -> s.entityName(name, "name")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return compounds.getByName(name).map(found -> new EntityRef(CHEMISTRY, found.name()));
    }

    /** The {@code CompoundName} a link names by slug, catalogued or not: what the graph may centre on before anyone catalogues it. */
    @Override
    public Optional<EntityRef> named(String slug) {
        MethodObserver methodObserver = observer.forMethod("named");
        // a slug typed into a URL is not always a name: counted, and answered as naming nothing
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        CompoundName name = CompoundName.of(slug);
        if (methodObserver.state(s -> s.entityName(name, "name")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(new EntityRef(CHEMISTRY, name));
    }

    @Override
    public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("relationsTouching");
        if (methodObserver.arguments(i -> i.notNull(refs, "refs")).observe(Level.WARN).isNotValid()) {
            return Stream.empty();
        }
        // the chemistry model keeps no relations yet: every ask is answered empty, and counted so the gap shows
        methodObserver.refused("relationsModelled").observe(Level.WARN);
        return Stream.empty();
    }

    @Override
    public Stream<NodeSummary> describe(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("describe");
        if (methodObserver.arguments(i -> i.notNull(refs, "refs")).observe(Level.WARN).isNotValid()) {
            return Stream.empty();
        }
        // one broken ref is counted and left out; the rest of the set is still answered
        List<EntityRef> asked = refs.stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, ref) -> s.valueObject(ref, "ref")))
                .toList();
        Set<CompoundName> names = new LinkedHashSet<>();
        for (EntityRef ref : asked) {
            if (ref.domain().equals(CHEMISTRY) && ref.name() instanceof CompoundName name) {
                names.add(name);
            }
        }
        if (names.isEmpty()) {
            return Stream.empty();
        }
        return compounds.findByNameSet(names).stream()
                .filter(methodObserver.validState(Level.WARN, (s, compound) -> s.namedEntity(compound, "compound")))
                .map(ChemistryRelations::summary);
    }

    private static NodeSummary summary(Compound compound) {
        return new NodeSummary(new EntityRef(CHEMISTRY, compound.name()), KIND, compound.commonName(),
                compound.compoundInfo().formula(), null, true);
    }
}
