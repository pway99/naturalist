package com.naturalist.catalog;

import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.resilience.Resilience;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReferenceRoutingTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private record Plants() implements DomainId {
        public String value() {
            return "plants";
        }
    }

    private static final class Compound extends EntityName {
        private Compound(String v) {
            super(v);
        }

        static Compound of(String v) {
            return new Compound(v);
        }

        protected int maxLength() {
            return 96;
        }
    }

    private static EntityReferences<Compound> provider(DomainId d, EntityRef... refs) {
        return new EntityReferences<>() {
            public DomainId domain() {
                return d;
            }

            public Class<Compound> referenceType() {
                return Compound.class;
            }

            public Stream<EntityRef> referencesTo(Compound t) {
                return Stream.of(refs);
            }
        };
    }

    @Test
    void groupsReferencesByDomain() {
        DomainId plants = new Plants();
        EntityRef ref = new EntityRef(plants, Compound.of("california-pipevine"));
        ReferenceRouting routing = new ReferenceRouting(List.of(provider(plants, ref)), Resilience.noOp());

        Map<DomainId, List<EntityRef>> found = routing.findReferencesTo(Compound.of("aristolochic-acid"));

        assertEquals(Set.of(plants), found.keySet());
        assertEquals(List.of(ref), found.get(plants));
        assertEquals(Set.of(plants), routing.domainsReferencing(Compound.class));
    }

    @Test
    void nullTargetYieldsEmptyMap() {
        ReferenceRouting routing = new ReferenceRouting(List.of(), Resilience.noOp());
        assertTrue(routing.findReferencesTo(null).isEmpty());
        assertTrue(routing.domainsReferencing(null).isEmpty());
    }

    /**
     * A provider that fails is left out of the answer, and the failure is counted as a swallowed
     * {@code referencesTo} under {@code invokeQuietly}.
     */
    @Test
    void aFailingProviderIsCountedAndLeftOut() {
        DomainId plants = new Plants();
        EntityReferences<Compound> failing = new EntityReferences<>() {
            public DomainId domain() {
                return plants;
            }

            public Class<Compound> referenceType() {
                return Compound.class;
            }

            public Stream<EntityRef> referencesTo(Compound t) {
                throw new IllegalStateException("provider down");
            }
        };
        ReferenceRouting routing = new ReferenceRouting(List.of(failing), Resilience.noOp());
        Map<DomainId, List<EntityRef>> found = routing.findReferencesTo(Compound.of("aristolochic-acid"));

        assertTrue(found.isEmpty());
        assertThat(counts.checks("ReferenceRouting.invokeQuietly.referencesTo"))
                .filteredOn(r -> "caught".equals(r.kind())
                        && "swallowed".equals(r.handling())
                        && Level.ERROR.tagValue().equals(r.level())
                        && "IllegalStateException".equals(r.exception()))
                .hasSize(1);
    }

    @Test
    void aMissingProviderListOrResilience_isRefused() {
        assertThatThrownBy(() -> new ReferenceRouting(null, Resilience.noOp()))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> new ReferenceRouting(List.of(), null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void aMissingTypeOrTarget_isAnsweredEmpty_andCounted() {
        ReferenceRouting routing = new ReferenceRouting(List.of(), Resilience.noOp());

        assertThat(routing.domainsReferencing(null)).isEmpty();
        assertThat(routing.findReferencesTo(null)).isEmpty();
        assertThat(counts.violations("ReferenceRouting.domainsReferencing.referenceType")).hasSize(1);
        assertThat(counts.violations("ReferenceRouting.findReferencesTo.target")).hasSize(1);
    }
}
