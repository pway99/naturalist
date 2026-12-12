package com.naturalist.library.clade;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.SearchResults;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.EntityName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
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

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final AtomicInteger lookups = new AtomicInteger();

    /** A clade catalog that knows no clade, and counts how often it is asked. */
    private final TreeOfLifeQuery noClades = new TreeOfLifeQuery() {
        @Override
        public Optional<CladeView> getByName(CladeName name) {
            lookups.incrementAndGet();
            return Optional.empty();
        }

        @Override
        public Optional<CladeView> outline(CladeName name) {
            lookups.incrementAndGet();
            return Optional.empty();
        }

        @Override
        public List<CladeStep> ancestry(CladeName name) {
            lookups.incrementAndGet();
            return List.of();
        }

        @Override
        public CladeView outlineOf(EolLineage lineage) {
            throw new AssertionError("outlineOf is read only by EOL's taxon pages");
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
        assertThat(counts.violationsUnder("CladesController.detail.slug")).hasSize(1);
        assertThat(counts.violations("CladesController.detail.slug")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(lookups).as("no lookup ran").hasValue(0);
    }

    @Test
    void unknownSlug_isNotFound_andIsCountedAtInfo() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller().detail(CladeName.of("unobtainium-clade"), response, model);

        assertThat(view).isEqualTo("library/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(counts.violationsUnder("CladesController.detail.knownSlug")).hasSize(1);
        assertThat(counts.violations("CladesController.detail.knownSlug")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(counts.violationsUnder("CladesController.detail.slug")).isEmpty();
    }

    @Test
    void aKnownClade_showsTheDescriptionOfItsSubject() {
        ExtendedModelMap model = new ExtendedModelMap();
        Description description = new Description("eight legs", "two body parts", "chelicerae", "Arachnida s.s.");

        String view = controllerKnowing(arachnida(description)).detail(CladeName.of("arachnida"),
                new MockHttpServletResponse(), model);

        assertThat(view).isEqualTo("clades/detail");
        assertThat(model.get("descriptionPreschool")).asString().contains("eight legs");
        assertThat(model.get("descriptionUniversity")).asString().contains("Arachnida s.s.");
        assertThat(counts.violationsUnder("CladesController.detail")).isEmpty();
    }

    @Test
    void aKnownCladeWithNoDescription_rendersWithoutOne_andIsCountedAtWarn() {
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controllerKnowing(arachnida(null)).detail(CladeName.of("arachnida"),
                new MockHttpServletResponse(), model);

        assertThat(view).isEqualTo("clades/detail");
        assertThat(model.get("descriptionPreschool")).isEqualTo("");
        assertThat(model.get("descriptionUniversity")).isEqualTo("");
        assertThat(counts.violations("CladesController.detail.description")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    private static CladeView arachnida(Description description) {
        CladeStep subject = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("arachnida"), "Arachnida", null, null,
                Optional.empty(), CladeRegion.ARACHNID, description, List.of());
        return new CladeView(subject, List.of(), List.of(), Map.of(CladeName.of("arachnida"), List.of()));
    }

    /** A controller over a tree of life that knows only {@code view}. */
    private static CladesController controllerKnowing(CladeView view) {
        TreeOfLifeQuery knowsOne = new TreeOfLifeQuery() {
            @Override
            public Optional<CladeView> getByName(CladeName name) {
                return view.subject().name().equals(name) ? Optional.of(view) : Optional.empty();
            }

            @Override
            public Optional<CladeView> outline(CladeName name) {
                return getByName(name);
            }

            @Override
            public List<CladeStep> ancestry(CladeName name) {
                throw new AssertionError("ancestry is not read by a clade page");
            }

            @Override
            public CladeView outlineOf(EolLineage lineage) {
                throw new AssertionError("outlineOf is read only by EOL's taxon pages");
            }

            @Override
            public CladeTreeNode tree() {
                throw new AssertionError("tree is not read by a clade page");
            }
        };
        return new CladesController(UNUSED_CATALOG, UNUSED_LINKER, knowsOne);
    }

    @Test
    void tree_anEmptyDatabasesBareRoot_isNotLinked() {
        CladeTreeNodeFixture fixture = new CladeTreeNodeFixture(
                TreeOfLifeQuery.CladeTreeNode.of(CladeName.of("life"), "Life", Optional.empty(), List.of()));
        ExtendedModelMap model = new ExtendedModelMap();

        String view = new CladesController(UNUSED_CATALOG, UNUSED_LINKER, fixture.query()).tree(model);

        assertThat(view).isEqualTo("clades/tree");
        assertThat(model.get("rootLinked")).isEqualTo(false);
    }

    @Test
    void tree_aRootWithAPage_isLinked() {
        TreeOfLifeQuery.CladeTreeNode eukaryota = TreeOfLifeQuery.CladeTreeNode.of(CladeName.of("eukaryota"),
                "Eukaryota", Optional.empty(), List.of());
        CladeView view = new CladeView(CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("eukaryota"), "Eukaryota",
                        null, null, Optional.empty(), CladeRegion.ROOT, null, List.of()), List.of(), List.of(),
                Map.of(CladeName.of("eukaryota"), List.of()));
        CladeTreeNodeFixture fixture = new CladeTreeNodeFixture(eukaryota, view);
        ExtendedModelMap model = new ExtendedModelMap();

        new CladesController(UNUSED_CATALOG, UNUSED_LINKER, fixture.query()).tree(model);

        assertThat(model.get("rootLinked")).isEqualTo(true);
    }

    /** A tree of life whose tree is {@code root}, and whose only clade page is {@code page}, if any. */
    private record CladeTreeNodeFixture(TreeOfLifeQuery.CladeTreeNode root, Optional<CladeView> page) {

        CladeTreeNodeFixture(TreeOfLifeQuery.CladeTreeNode root) {
            this(root, Optional.empty());
        }

        CladeTreeNodeFixture(TreeOfLifeQuery.CladeTreeNode root, CladeView page) {
            this(root, Optional.of(page));
        }

        TreeOfLifeQuery query() {
            return new TreeOfLifeQuery() {
                @Override
                public Optional<CladeView> getByName(CladeName name) {
                    return page.filter(view -> view.subject().name().equals(name));
                }

                @Override
                public Optional<CladeView> outline(CladeName name) {
                    return getByName(name);
                }

                @Override
                public List<CladeStep> ancestry(CladeName name) {
                    throw new AssertionError("ancestry is not read by the tree page");
                }

                @Override
                public CladeView outlineOf(EolLineage lineage) {
                    throw new AssertionError("outlineOf is read only by EOL's taxon pages");
                }

                @Override
                public CladeTreeNode tree() {
                    return root;
                }
            };
        }
    }

    @Test
    void insecta_redirectsToTheInsectOrders() {
        String view = controller().detail(CladeName.of("insecta"), new MockHttpServletResponse(), new ExtendedModelMap());

        assertThat(view).isEqualTo("redirect:/insects/orders");
        assertThat(counts.violationsUnder("CladesController.detail")).isEmpty();
    }
}
