package com.naturalist.ecology.journal;

import com.naturalist.vertebrates.VertebratesDomain;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.arachnids.ArachnidRankName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.MockDomainService;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

/**
 * In-memory {@link ParticipantRefCodec} over the organism domains a participant comes from: the
 * api-only counterpart of the composition root's codec, which delegates to the domains' own resolvers. It
 * rebuilds the same {@link InsectsDomain} / {@link PlantsDomain} / {@link ArachnidsDomain} / {@link VertebratesDomain}
 * references the fixtures' JSON does.
 */
@MockDomainService
class EcologyParticipantRefCodecMock implements ParticipantRefCodec {

    private static final Observer observer = Observer.forClass(EcologyParticipantRefCodecMock.class);

    private static final InsectsDomain INSECTS = new InsectsDomain();
    private static final PlantsDomain PLANTS = new PlantsDomain();
    private static final ArachnidsDomain ARACHNIDS = new ArachnidsDomain();
    private static final VertebratesDomain VERTEBRATES = new VertebratesDomain();

    @Override
    public boolean supports(EntityRef ref) {
        if (observer.arguments("supports", i -> i.valueObject(ref, "ref")).observe(Level.WARN).isNotValid()) {
            return false;
        }
        return ref.name() instanceof InsectRankName || ref.name() instanceof PlantRankName
                || ref.name() instanceof ArachnidRankName || ref.name() instanceof VertebrateRankName;
    }

    @Override
    public String rankOf(EntityRef ref) {
        observer.arguments("rankOf", i -> i
                .valueObject(ref, "ref")
                .isTrue(ref, r -> r.name() instanceof InsectRankName || r.name() instanceof PlantRankName
                                || r.name() instanceof ArachnidRankName || r.name() instanceof VertebrateRankName,
                        "knownRankedName"))
                .throwWhenInvalid();
        if (ref.name() instanceof InsectRankName insect) {
            return insect.rank().name();
        }
        if (ref.name() instanceof ArachnidRankName arachnid) {
            return arachnid.rank().name();
        }
        if (ref.name() instanceof VertebrateRankName vertebrate) {
            return vertebrate.rank().name();
        }
        return ((PlantRankName) ref.name()).rank().name();
    }

    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        if (methodObserver.arguments(i -> i
                .notBlank(domain, "domain")
                .isTrue(INSECTS.value().equals(domain) || PLANTS.value().equals(domain)
                        || ARACHNIDS.value().equals(domain) || VERTEBRATES.value().equals(domain), "knownDomain")
                .notBlank(rank, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .kebabFormat(name, "name"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (INSECTS.value().equals(domain)) {
            if (methodObserver.state(s -> s
                    .isTrue(linealRank, InsectRankName::isInsectRank, "insectRank"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            return new EntityRef(INSECTS, (EntityName) InsectRankName.of(name, linealRank));
        }
        if (ARACHNIDS.value().equals(domain)) {
            if (methodObserver.state(s -> s
                    .isTrue(linealRank, ArachnidRankName::isArachnidRank, "arachnidRank"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            return new EntityRef(ARACHNIDS, (EntityName) ArachnidRankName.of(name, linealRank));
        }
        if (VERTEBRATES.value().equals(domain)) {
            if (methodObserver.state(s -> s
                    .isTrue(linealRank, VertebrateRankName::isVertebrateRank, "vertebrateRank"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            return new EntityRef(VERTEBRATES, (EntityName) VertebrateRankName.of(name, linealRank));
        }
        if (methodObserver.state(s -> s
                .isTrue(linealRank, PlantRankName::isPlantRank, "plantRank"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return new EntityRef(PLANTS, (EntityName) PlantRankName.of(name, linealRank));
    }
}
