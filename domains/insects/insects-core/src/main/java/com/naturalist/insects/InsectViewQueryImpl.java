package com.naturalist.insects;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@DomainService
class InsectViewQueryImpl implements InsectViewQuery {
    private static final Observer observer = Observer.forClass(InsectViewQueryImpl.class);

    private final InsectViewFactory viewFactory;

    InsectViewQueryImpl(InsectQuery insectQuery) {
        Objects.requireNonNull(insectQuery, "insectQuery");
        this.viewFactory = new InsectViewFactory(insectQuery);
    }

    @Override
    public Optional<InsectViews.RankPage> rankPage(InsectRankName name, @Nullable NaturalistName viewer) {
        observer.arguments("rankPage", i -> i
                .identifier(name, "name")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        return viewFactory.buildRankPage(name, viewer);
    }

    @Override
    public Optional<InsectSpeciesView> speciesView(InsectSpeciesName species, @Nullable NaturalistName viewer) {
        MethodObserver methodObserver = observer.forMethod("speciesView");
        methodObserver.arguments(i -> i
                .entityName(species, "species")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        Optional<InsectViews.RankPage> page = viewFactory.buildRankPage(species, viewer);
        // a species page always carries its species; one that does not is a defect of the factory, not of the caller
        if (page.isPresent() && methodObserver.state(s -> s
                .notNull(page.get().insect().species(), "speciesPresent"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        return page.map(found -> InsectSpeciesViews.of(found, viewer != null));
    }

    @Override
    public Page<InsectViews.SpeciesCard> speciesCards(PageRequest request, @Nullable NaturalistName viewer) {
        observer.arguments("speciesCards", i -> i
                .valueObject(request, "request")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        return viewFactory.speciesCards(request, viewer);
    }

    @Override
    public Page<InsectViews.SpeciesCard> collectedBy(NaturalistName viewer, Set<InsectSpeciesName> recordedElsewhere,
                                                     PageRequest request) {
        observer.arguments("collectedBy", i -> i
                .entityName(viewer, "viewer")
                .entityNameCollection(recordedElsewhere, "recordedElsewhere")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return viewFactory.collectedBy(viewer, recordedElsewhere, request);
    }

    @Override
    public Page<InsectViews.RankCard> orderCards(PageRequest request) {
        observer.arguments("orderCards", i -> i.valueObject(request, "request")).throwWhenInvalid();
        return viewFactory.orderCards(request);
    }

    @Override
    public Page<InsectViews.RankCard> familyCards(PageRequest request) {
        observer.arguments("familyCards", i -> i.valueObject(request, "request")).throwWhenInvalid();
        return viewFactory.familyCards(request);
    }

    @Override
    public Page<InsectViews.RankCard> genusCards(PageRequest request) {
        observer.arguments("genusCards", i -> i.valueObject(request, "request")).throwWhenInvalid();
        return viewFactory.genusCards(request);
    }
}
