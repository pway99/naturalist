package com.naturalist.library.clade;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.SearchResults;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.EntityName;
import com.naturalist.library.CladeQuery;
import com.naturalist.library.CladeView;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The library clade page binds its slug as a {@link CladeName}: a slug that is not kebab case is refused before the
 * clade catalog is asked, and one the catalog does not hold is refused after; each is the not-found page, counted
 * at INFO (B1).
 */
class CladesControllerTest {

    SimpleMeterRegistry meters;

    @BeforeEach
    void addMeters() {
        meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void removeMeters() {
        Metrics.removeRegistry(meters);
    }

    private final AtomicInteger lookups = new AtomicInteger();

    /** A clade catalog that knows no clade, and counts how often it is asked. */
    private final CladeQuery noClades = new CladeQuery() {
        @Override
        public Optional<CladeView> getBySlug(String slug) {
            lookups.incrementAndGet();
            return Optional.empty();
        }

        @Override
        public CladeTreeNode tree() {
            throw new AssertionError("tree is not read by a clade page");
        }
    };

    /** The cross-domain catalog; a refused clade page never reaches it. */
    private static final Catalog UNUSED_CATALOG = new Catalog() {
        @Override
        public SearchResults search(String text) {
            throw new AssertionError("not read");
        }

        @Override
        public Set<DomainId> domainsReferencing(Class<? extends EntityName> referenceType) {
            throw new AssertionError("not read");
        }

        @Override
        public Map<DomainId, List<EntityRef>> findReferencesTo(EntityName target) {
            throw new AssertionError("not read");
        }

        @Override
        public Optional<EntityRef> findBySlug(String slug) {
            throw new AssertionError("not read");
        }
    };

    private static final EntityRefLinker UNUSED_LINKER = ref -> {
        throw new AssertionError("not read");
    };

    private CladesController controller() {
        return new CladesController(UNUSED_CATALOG, UNUSED_LINKER, noClades);
    }

    @Test
    void slugNotASlug_isNotFound_andIsCounted_beforeTheCatalogIsAsked() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller().detail(CladeName.of("Not_A_Clade"), response, model);

        assertThat(view).isEqualTo("library/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(model.get("name")).isEqualTo("Not_A_Clade");
        assertThat(violated("CladesController.detail.slug")).isEqualTo(1.0);
        assertThat(levelOf("CladesController.detail.slug")).isEqualTo("info");
        assertThat(lookups).as("no lookup ran").hasValue(0);
    }

    @Test
    void unknownSlug_isNotFound_andIsCountedAtInfo() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller().detail(CladeName.of("unobtainium-clade"), response, model);

        assertThat(view).isEqualTo("library/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(violated("CladesController.detail.knownSlug")).isEqualTo(1.0);
        assertThat(levelOf("CladesController.detail.knownSlug")).isEqualTo("info");
        assertThat(violated("CladesController.detail.slug")).isZero();
    }

    @Test
    void insecta_redirectsToTheInsectOrders() {
        String view = controller().detail(CladeName.of("insecta"), new MockHttpServletResponse(), new ExtendedModelMap());

        assertThat(view).isEqualTo("redirect:/insects/orders");
        assertThat(violated("CladesController.detail")).isZero();
    }

    /** The {@code level} tag the violated check {@code check} was counted under. */
    private String levelOf(String check) {
        return meters.find("naturalist.invariant.check").tag("name", check).tag("outcome", "violated")
                .counter().getId().getTag("level");
    }

    /** Every violated check named {@code check} or nested under it ({@code check.<rule>}), summed. */
    private double violated(String check) {
        return meters.find("naturalist.invariant.check").tag("outcome", "violated").counters().stream()
                .filter(counter -> {
                    String name = String.valueOf(counter.getId().getTag("name"));
                    return name.equals(check) || name.startsWith(check + ".");
                })
                .mapToDouble(Counter::count)
                .sum();
    }
}
