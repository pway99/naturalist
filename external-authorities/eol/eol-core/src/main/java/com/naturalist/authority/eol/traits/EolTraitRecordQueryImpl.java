package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.AttributionCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@DomainService
class EolTraitRecordQueryImpl
        extends AbstractEntityQuery<EolTraitName, EolTrait, TraitCollection, EolTraitRepository.TraitRepository>
        implements EolTraitQuery.TraitQuery {

    private final EolInheritedRecords inherited;
    private final EolTraitAttributions attributions;

    EolTraitRecordQueryImpl(EolTraitRepository.TraitRepository repository,
                            EolInheritedRecords inherited,
                            EolTraitAttributions attributions) {
        super(repository);
        this.inherited = inherited;
        this.attributions = attributions;
    }

    @Override
    public TraitCollection findByNameSet(Set<EolTraitName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return TraitCollection.of(repository().getByEntityNameSet(names));
    }

    /**
     * Four selects at most: the page's counts per predicate, its inherited links, the inherited records (a page
     * inherits a few dozen at most, so they are read whole), and the own records of this page of results.
     */
    @Override
    public Page<EolTrait> forPage(EolPageId page, EolTermUri predicate, PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("forPage");
        methodObserver.arguments(i -> i
                .namedValue(page, "page")
                .namedValue(predicate, "predicate")
                .criteria(request, "request"))
                .throwWhenInvalid();
        // no count means no own records; a stored count below 1 is counted and read as none
        Integer counted = repository().getPredicateCounts(page).get(predicate);
        int ownCount = counted == null || methodObserver.state(i -> i
                .atLeast(counted, 1, "ownCount"))
                .observe(Level.WARN)
                .isNotValid() ? 0 : counted;
        List<EolTrait> inheritedRecords = inherited.of(page).stream()
                .filter(trait -> predicate.equals(trait.predicate()))
                .toList();

        int offset = request.offset();
        int pageSize = request.pageSize();
        List<EolTrait> content = new ArrayList<>();
        int ownRead = 0;
        if (offset < ownCount) {
            List<EolTrait> own = repository().getByPageAndPredicate(page, predicate, request).content();
            ownRead = own.size();
            own.stream()
                    .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "trait")))
                    .forEach(content::add);
        }
        int from = Math.min(Math.max(0, offset - ownCount), inheritedRecords.size());
        int to = Math.min(from + pageSize - ownRead, inheritedRecords.size());
        content.addAll(inheritedRecords.subList(from, Math.max(from, to)));

        int total = ownCount + inheritedRecords.size();
        int remaining = Math.max(0, total - Math.min(offset + pageSize, total));
        int pagesAheadKnown = request.lookahead() == 0
                ? 0
                : Math.min((remaining + pageSize - 1) / pageSize, request.lookahead());
        boolean moreBeyondLookahead = remaining > request.lookahead() * pageSize;
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    /** Two selects at most: the records' resources and their metadata. An invalid record is counted and skipped. */
    @Override
    public AttributionCollection attributions(TraitCollection traits) {
        MethodObserver methodObserver = observer().forMethod("attributions");
        methodObserver.arguments(i -> i
                .notNull(traits, "traits"))
                .throwWhenInvalid();
        if (traits.isEmpty()) {
            return AttributionCollection.empty();
        }
        return AttributionCollection.of(attributions.of(traits.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, trait) -> i.namedEntity(trait, "trait")))
                .sorted(EolInheritedRecords.BY_NAME)
                .toList()).values());
    }

    @Override
    public PartnerCollection partners(EolPartnerSearch search) {
        observer().arguments("partners", i -> i
                .criteria(search, "search"))
                .throwWhenInvalid();
        return repository().partners(search);
    }
}
