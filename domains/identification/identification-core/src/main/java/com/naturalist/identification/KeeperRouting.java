package com.naturalist.identification;

import com.naturalist.catalog.DomainId;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Optional;

/**
 * Finds the keeper of a domain's rank photos. A domain without one is a normal answer, for the caller to refuse; two
 * keepers of one domain are a defect.
 */
final class KeeperRouting {

    private static final Observer observer = Observer.forClass(KeeperRouting.class);

    private KeeperRouting() {
    }

    static Optional<RankPhotoKeeper<?>> route(DomainId domain, List<RankPhotoKeeper<?>> keepers) {
        MethodObserver methodObserver = observer.forMethod("route");
        methodObserver.arguments(i -> i
                .valueObject(domain, "domain")
                .notNull(keepers, "keepers")
                .noNullElements(keepers, "keepers"))
                .throwWhenInvalid();
        List<RankPhotoKeeper<?>> matching = keepers.stream()
                .filter(keeper -> keeper.domain().value().equals(domain.value()))
                .toList();
        methodObserver.state(s -> s
                .atMost(matching.size(), 1, "oneKeeperPerDomain"))
                .throwWhenInvalid();
        return matching.stream().findFirst();
    }
}
