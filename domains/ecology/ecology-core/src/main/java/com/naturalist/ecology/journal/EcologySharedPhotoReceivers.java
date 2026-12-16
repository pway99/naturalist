package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The {@link SharedPhotoReceiver}s the app gathers from its organism domains, by the domain each answers for: the
 * review queue's approval, a correction that moves a shared photo, and the participant picker's ancestors all pick the
 * receiver of one domain here. One receiver per domain ({@code oneReceiverPerDomain}), or a caller could not tell which
 * writes the photo.
 */
@DomainService
class EcologySharedPhotoReceivers {

    private static final Observer observer = Observer.forClass(EcologySharedPhotoReceivers.class);

    /** The receivers by the value of the domain each answers for. */
    private final Map<String, SharedPhotoReceiver> byDomain;

    EcologySharedPhotoReceivers(List<SharedPhotoReceiver> receivers) {
        Objects.requireNonNull(receivers, "receivers");
        Map<String, SharedPhotoReceiver> gathered = new LinkedHashMap<>();
        receivers.forEach(receiver -> gathered.putIfAbsent(receiver.domain().value(), receiver));
        observer.state("constructor", s -> s
                .isTrue(gathered.size() == receivers.size(), "oneReceiverPerDomain"))
                .throwWhenInvalid();
        this.byDomain = Map.copyOf(gathered);
    }

    /** The receiver of {@code domain}, or null when no organism domain answers for it. */
    @Nullable
    SharedPhotoReceiver forDomain(DomainId domain) {
        if (observer.arguments("forDomain", i -> i
                .valueObject(domain, "domain"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return byDomain.get(domain.value());
    }

    /** The domains that have a receiver, by value. */
    Collection<String> domains() {
        return byDomain.keySet();
    }
}
