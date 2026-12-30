package com.naturalist.ecology.journal;

import com.naturalist.vertebrates.VertebratesDomain;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantsDomain;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stands in for the organism domains a shared photo reaches: one {@link SharedPhotoReceiver} for each domain the
 * journal fixtures and their corrections draw from (insects, plants, arachnids and vertebrates), each recording what it was handed.
 * Like the real domains, a share and a withdraw are idempotent on the photo: {@link #listed()} is what each rank's page
 * would show. A test scripts the ancestors a receiver lists with {@link #listAncestors}, and one failing withdraw with
 * {@link #failNextWithdraw}. The journal's tests write no organism domain.
 */
public final class EcologyRecordingSharedPhotoReceivers {

    /** One photo a receiver was handed: everything that reaches the organism domain. */
    public record Shared(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
    }

    /** One photo listed on one rank's page. */
    public record Listing(EntityRef subject, PhotoId photo) {
    }

    private final List<Shared> shared = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();
    private final Set<Listing> listed = new LinkedHashSet<>();
    private final Map<EntityRef, List<EntityRef>> ancestors = new LinkedHashMap<>();
    private int ancestorReads;
    private boolean failNextWithdraw;
    private EntityRef failNextShareOf;
    private final List<SharedPhotoReceiver> receivers = List.of(
            new Recording(new InsectsDomain()), new Recording(new PlantsDomain()), new Recording(new ArachnidsDomain()),
            new Recording(new VertebratesDomain()));

    /** The receivers, one per domain, as the app gathers its own. */
    public List<SharedPhotoReceiver> receivers() {
        return receivers;
    }

    /** What every receiver was handed to share, in order. */
    public List<Shared> shared() {
        return List.copyOf(shared);
    }

    /** Every share and withdraw, in order, as {@code share <subject>} or {@code withdraw <subject>}. */
    public List<String> calls() {
        return List.copyOf(calls);
    }

    /** The photos each rank's page lists now: shares add, withdraws take away. */
    public Set<Listing> listed() {
        return Set.copyOf(listed);
    }

    /** Lists {@code subject} as already on its page, as an approved share left it. */
    public void list(EntityRef subject, PhotoId photo) {
        listed.add(new Listing(subject, photo));
    }

    /** The catalogue's ancestors of {@code subject}, nearest first, as its domain's receiver answers them; null for a broken answer. */
    public void listAncestors(EntityRef subject, @Nullable List<EntityRef> nearestFirst) {
        ancestors.put(subject, nearestFirst == null ? null : List.copyOf(nearestFirst));
    }

    /** How many times any receiver was asked for ancestors. */
    public int ancestorReads() {
        return ancestorReads;
    }

    /** The next withdraw, of any domain, fails once with nothing removed. */
    public void failNextWithdraw() {
        failNextWithdraw = true;
    }

    /** The next share for {@code subject} throws, as an organism domain that could not be written would. */
    public void failNextShareOf(EntityRef subject) {
        failNextShareOf = subject;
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
            if (subject.equals(failNextShareOf)) {
                failNextShareOf = null;
                throw new IllegalStateException("The organism domain could not be written.");
            }
            shared.add(new Shared(subject, photo, naturalist, observedOn));
            calls.add("share " + subject.displayLabel());
            listed.add(new Listing(subject, photo));
        }

        @Override
        public void withdraw(EntityRef subject, PhotoId photo, NaturalistName naturalist) {
            if (failNextWithdraw) {
                failNextWithdraw = false;
                throw new IllegalStateException("The organism domain could not be written.");
            }
            calls.add("withdraw " + subject.displayLabel());
            listed.remove(new Listing(subject, photo));
        }

        @Override
        public Map<EntityRef, List<EntityRef>> ancestors(Set<EntityRef> subjects) {
            ancestorReads++;
            Map<EntityRef, List<EntityRef>> answer = new LinkedHashMap<>();
            for (EntityRef subject : subjects) {
                if (domain.value().equals(subject.domain().value()) && ancestors.containsKey(subject)) {
                    answer.put(subject, ancestors.get(subject));
                }
            }
            return answer;
        }
    }
}
