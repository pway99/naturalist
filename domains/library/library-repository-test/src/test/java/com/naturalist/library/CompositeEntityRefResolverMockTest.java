package com.naturalist.library;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observability.Level;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantsDomain;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompositeEntityRefResolverMockTest {

    private final CompositeEntityRefResolverMock composite = new CompositeEntityRefResolverMock(
            List.of(new InsectsEntityRefResolverMock(), new PlantsEntityRefResolverMock()));

    @Test
    void resolveDispatchesOnTheDomainSlug() {
        EntityRef insect = composite.resolve("insects", "ORDER", "lepidoptera");
        EntityRef plant = composite.resolve("plants", "GENUS", "thymus");

        assertThat(insect.domain()).isEqualTo(new InsectsDomain());
        assertThat(insect.name()).isEqualTo(InsectOrderName.of("lepidoptera"));
        assertThat(plant.domain()).isEqualTo(new PlantsDomain());
        assertThat(plant.name()).isEqualTo(PlantGenusName.of("thymus"));
    }

    @Test
    void rankOfDispatchesOnTheSubjectsOwnDomain() {
        EntityRef insect = new EntityRef(new InsectsDomain(), InsectOrderName.of("lepidoptera"));
        EntityRef plant = new EntityRef(new PlantsDomain(), (EntityName) PlantGenusName.of("thymus"));

        assertThat(composite.rankOf(insect)).isEqualTo("ORDER");
        assertThat(composite.rankOf(plant)).isEqualTo("GENUS");
    }

    @Test
    void bothDirectionsRoundTripForEitherDomain() {
        for (EntityRef original : List.of(
                new EntityRef(new InsectsDomain(), InsectOrderName.of("lepidoptera")),
                new EntityRef(new PlantsDomain(), (EntityName) PlantGenusName.of("thymus")))) {

            EntityRef roundTripped = composite.resolve(
                    original.domain().value(),
                    composite.rankOf(original),
                    NamedValues.value(original.name()));

            assertThat(roundTripped).isEqualTo(original);
        }
    }

    @Test
    void resolveAnswersNullForADomainNoDelegateClaims() {
        assertThat(composite.resolve("chemistry", "GENUS", "whatever")).isNull();
    }

    @Test
    void resolveAnswersNullForARankTheDomainDoesNotCatalogue() {
        assertThat(composite.resolve("plants", "SUBSPECIES", "anything")).isNull();
        assertThat(composite.resolve("insects", "NOT_A_RANK", "lepidoptera")).isNull();
    }

    @Test
    void rankOfRefusesASubjectNoDelegateClaims() {
        EntityRef chemistry = new EntityRef(() -> "chemistry", InsectOrderName.of("lepidoptera"));

        assertThatThrownBy(() -> composite.rankOf(chemistry))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[CompositeEntityRefResolverMock.rankOf.knownDomain]");
    }

    /**
     * The collision rule {@code CatalogAssembly} applies to {@code DomainId}s, applied to
     * resolvers: two delegates claiming one slug is a wiring error, caught at construction rather
     * than silently settled by list order.
     */
    @Test
    void twoDelegatesClaimingOneSlugIsRejectedAtConstruction() {
        assertThatThrownBy(() -> new CompositeEntityRefResolverMock(List.of(
                new InsectsEntityRefResolverMock(), new InsectsEntityRefResolverMock())))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[CompositeEntityRefResolverMock.constructor.uniqueDomain]");
    }

    @Test
    void anEmptyDelegateListIsRejected() {
        assertThatThrownBy(() -> new CompositeEntityRefResolverMock(List.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[CompositeEntityRefResolverMock.constructor.delegates]");
    }

    /** A null delegate is a wiring error: counted and refused, never an NPE at its {@code domain()}. */
    @Test
    void aNullDelegateIsCountedAndRejected() {
        List<EntityRefResolver> delegates = Arrays.asList(new InsectsEntityRefResolverMock(), null);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> new CompositeEntityRefResolverMock(delegates))
                    .isInstanceOf(InvariantViolationException.class)
                    .hasMessageContaining("[CompositeEntityRefResolverMock.constructor.delegatesNonNull]");
        } finally {
            Metrics.removeRegistry(meters);
        }

        Counter counter = meters.find("naturalist.invariant.check")
                .tag("name", "CompositeEntityRefResolverMock.constructor.delegatesNonNull")
                .tag("kind", "argument")
                .tag("level", Level.ERROR.tagValue())
                .tag("outcome", "violated")
                .counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }

    /** A delegate that names no domain is a wiring error: counted and refused, never an NPE at its slug. */
    @Test
    void aDelegateWithNoDomainIsCountedAndRejected() {
        EntityRefResolver nameless = new EntityRefResolver() {
            @Override
            public DomainId domain() {
                return null;
            }

            @Override
            public String rankOf(EntityRef subject) {
                return null;
            }

            @Override
            public EntityRef resolve(String domain, String rank, String name) {
                return null;
            }
        };
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> new CompositeEntityRefResolverMock(List.of(nameless)))
                    .isInstanceOf(InvariantViolationException.class)
                    .hasMessageContaining("[CompositeEntityRefResolverMock.constructor.delegateDomain]");
        } finally {
            Metrics.removeRegistry(meters);
        }

        Counter counter = meters.find("naturalist.invariant.check")
                .tag("name", "CompositeEntityRefResolverMock.constructor.delegateDomain")
                .tag("kind", "state")
                .tag("level", Level.ERROR.tagValue())
                .tag("outcome", "violated")
                .counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }

    /** Asking a composite for its one domain is a wiring defect: counted at ERROR, then refused. */
    @Test
    void theCompositeCannotNameASingleDomain() {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(composite::domain)
                    .isExactlyInstanceOf(UnsupportedOperationException.class)
                    .hasMessageContaining("several domains");
        } finally {
            Metrics.removeRegistry(meters);
        }

        Counter counter = meters.find("naturalist.invariant.check")
                .tag("name", "CompositeEntityRefResolverMock.domain.singleDomain")
                .tag("kind", "state")
                .tag("level", Level.ERROR.tagValue())
                .tag("outcome", "violated")
                .counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }
}
