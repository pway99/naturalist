package com.naturalist.plants;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.EntityRefResolver;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

/**
 * Production {@link EntityRefResolver} for plant-side citation subjects — the plants sibling of
 * {@code InsectsEntityRefResolver}. Registered as a {@code @DomainService} bean so the app can
 * composite it with the other subject domains' resolvers.
 *
 * <p>The rank discriminator lives in the concrete {@link PlantRankName} permit, so both directions
 * dispatch on it: {@link #rankOf} reads {@code rank()} off the typed name, {@link #resolve} rebuilds
 * the permit via {@link PlantRankName#of(String, LinealRank)}.
 *
 * <h2>Why the stored rank matters more here than for insects</h2>
 * Plants' catalog has genuinely carried the same slug at two ranks — a genus {@code citrus} and a
 * species {@code citrus} are different subjects. {@code EntityName} equality is class-qualified, so
 * the two never compare equal in memory, but the stored form is three flat slugs: dropping or
 * guessing {@code subject_rank} would silently alias them. Round-tripping a plant subject is
 * therefore only correct while the rank column is carried faithfully.
 *
 * <h2>Four ranks, no subspecies</h2>
 * {@link PlantRankName#of} admits ORDER, FAMILY, GENUS and SPECIES only — plants expresses
 * infraspecific detail as a {@code Cultivar}, a separate axis, not as a rank. A stored
 * {@code SUBSPECIES} row therefore resolves to null here (counted) where the insects resolver
 * would accept it.
 * That asymmetry is the domains' rank ladders differing, not a defect: see
 * {@code docs/plans/organism-domain-blueprint.md} section D.
 *
 * <p>Note that a {@code Cultivar} is consequently <em>not</em> addressable as a citation subject
 * through this resolver. Citing one would mean carrying the cultivar name as a fourth stored
 * component, which the {@code CitationAssociation} shape does not have.
 */
@DomainService
public final class PlantsEntityRefResolver implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(PlantsEntityRefResolver.class);

    private static final PlantsDomain PLANTS = new PlantsDomain();

    @Override
    public DomainId domain() {
        return PLANTS;
    }

    @Override
    public String rankOf(EntityRef subject) {
        observer.arguments("rankOf", i -> i
                .valueObject(subject, "subject")
                .isTrue(subject, s -> s.name() instanceof PlantRankName, "isPlantRankName"))
                .throwWhenInvalid();
        PlantRankName rankName = (PlantRankName) subject.name();
        return rankName.rank().name();
    }

    /**
     * Answers null, counted at {@code WARN}, when the stored slugs name no plant subject (another
     * domain, a rank plants does not catalogue, a malformed name): the association carrying the
     * null subject fails its own invariants, and its consumer decides (J4).
     */
    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        if (methodObserver.arguments(i -> i
                .isTrue(PLANTS.value().equals(domain), "isPlantsDomain")
                .notBlank(rank, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .kebabFormat(name, "name"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (methodObserver.state(s -> s
                .isTrue(linealRank, PlantRankName::isPlantRank, "isPlantRank"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        // PlantRankName is a sealed interface whose permits separately implement EntityName —
        // the conversion needs an explicit cast rather than a plain return.
        return new EntityRef(PLANTS, (EntityName) PlantRankName.of(name, linealRank));
    }
}
