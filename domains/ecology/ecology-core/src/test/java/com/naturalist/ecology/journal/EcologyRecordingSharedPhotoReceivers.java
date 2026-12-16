package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantsDomain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Stands in for the organism domains an approved photo reaches: one {@link SharedPhotoReceiver} for each domain the
 * journal fixtures draw from (insects and plants), each recording what it was handed. The journal's tests write no
 * organism domain.
 */
public final class EcologyRecordingSharedPhotoReceivers {

    /** One photo a receiver was handed: everything that reaches the organism domain. */
    public record Shared(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
    }

    private final List<Shared> shared = new ArrayList<>();
    private final List<SharedPhotoReceiver> receivers = List.of(
            new Recording(new InsectsDomain()), new Recording(new PlantsDomain()));

    /** The receivers, one per domain, as the app gathers its own. */
    public List<SharedPhotoReceiver> receivers() {
        return receivers;
    }

    /** What every receiver was handed, in order. */
    public List<Shared> shared() {
        return List.copyOf(shared);
    }

    private final class Recording implements SharedPhotoReceiver {

        private final DomainId domain;

        Recording(DomainId domain) {
            this.domain = domain;
        }

        @Override
        public DomainId domain() {
            return domain;
        }

        @Override
        public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
            shared.add(new Shared(subject, photo, naturalist, observedOn));
        }
    }
}
