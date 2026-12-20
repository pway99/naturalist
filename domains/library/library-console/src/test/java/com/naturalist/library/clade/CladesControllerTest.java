package com.naturalist.library.clade;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeInfoTestEntitySource;
import com.naturalist.clades.CladeName;
import com.naturalist.clades.CladeReference;
import com.naturalist.clades.CladeReferenceTestEntitySource;
import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.InsectsTestContext;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The library clade page binds its slug as a {@link CladeName}: a slug that is not kebab case is refused before the
 * clade catalog is asked, and one the catalog does not hold is refused after; each is the not-found page, counted
 * at INFO (B1).
 */
class CladesControllerTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    /** Every call the controller made on the tree of life and the catalog, as {@code Port.method}, in order. */
    private final List<String> reads = new ArrayList<>();

    private static final EntityRefLinker UNUSED_LINKER = ref -> {
        throw new AssertionError("not read");
    };

    /** A controller over the real tree of life. */
    private CladesController controller() {
        return controller(CladesTestContext.create(nte).treeOfLifeQuery());
    }

    /** A controller over {@code treeOfLife} and a catalog of the insects, its calls on either noted in {@link #reads}. */
    private CladesController controller(TreeOfLifeQuery treeOfLife) {
        Catalog insects = CatalogAssembly.from(InsectsTestContext.create(nte).catalogContribution());
        return new CladesController(noted(Catalog.class, insects), UNUSED_LINKER,
                noted(TreeOfLifeQuery.class, treeOfLife));
    }

    /** {@code real}, every call on it noted in {@link #reads} before it answers. */
    private <T> T noted(Class<T> port, T real) {
        return port.cast(Proxy.newProxyInstance(port.getClassLoader(), new Class<?>[]{port}, (proxy, method, arguments) -> {
            reads.add(port.getSimpleName() + "." + method.getName());
            return method.invoke(real, arguments);
        }));
    }

    /** The {@link #reads} of the tree of life alone. */
    private List<String> treeOfLifeReads() {
        return reads.stream().filter(read -> read.startsWith("TreeOfLifeQuery.")).toList();
    }

    @Test
    void slugNotASlug_isNotFound_andIsCounted_beforeTheCatalogIsAsked() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller().detail(CladeName.of("Not_A_Clade"), response, model);

        assertThat(view).isEqualTo("library/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(model.get("name")).isEqualTo("Not_A_Clade");
        assertThat(nte.counts().violationsUnder("CladesController.detail.slug")).hasSize(1);
        assertThat(nte.counts().violations("CladesController.detail.slug")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(reads).as("no lookup ran").isEmpty();
    }

    @Test
    void unknownSlug_isNotFound_andIsCountedAtInfo() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller().detail(CladeName.of("unobtainium-clade"), response, model);

        assertThat(view).isEqualTo("library/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(nte.counts().violationsUnder("CladesController.detail.knownSlug")).hasSize(1);
        assertThat(nte.counts().violations("CladesController.detail.knownSlug")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(nte.counts().violationsUnder("CladesController.detail.slug")).isEmpty();
        assertThat(reads).as("the cross-domain catalog is not asked").containsExactly("TreeOfLifeQuery.getByName");
    }

    @Test
    void aKnownClade_showsTheDescriptionOfItsSubject() {
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller().detail(CladeName.of("arachnida"), new MockHttpServletResponse(), model);

        assertThat(view).isEqualTo("clades/detail");
        assertThat(model.get("descriptionPreschool")).asString().contains("eight legs");
        assertThat(model.get("descriptionUniversity")).asString().contains("Class Arachnida within Chelicerata");
        assertThat(nte.counts().violationsUnder("CladesController.detail")).isEmpty();
        assertThat(treeOfLifeReads()).containsExactly("TreeOfLifeQuery.getByName");
    }

    @Test
    void aKnownCladeWithNoDescription_rendersWithoutOne_andIsCountedAtWarn() {
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller(knowingOnly(undescribedArachnida())).detail(CladeName.of("arachnida"),
                new MockHttpServletResponse(), model);

        assertThat(view).isEqualTo("clades/detail");
        assertThat(model.get("descriptionPreschool")).isEqualTo("");
        assertThat(model.get("descriptionUniversity")).isEqualTo("");
        assertThat(nte.counts().violations("CladesController.detail.description")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(reads).containsExactly("TreeOfLifeQuery.getByName");
    }

    private static CladeView undescribedArachnida() {
        CladeStep subject = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("arachnida"), "Arachnida", null, null,
                Optional.empty(), CladeRegion.ARACHNID, null, List.of());
        return new CladeView(subject, List.of(), List.of(), Map.of(CladeName.of("arachnida"), List.of()));
    }

    /**
     * A tree of life that knows only {@code view}. The real one cannot hand over a clade without a description: a stored
     * clade without one is invalid, and the tree leaves it out.
     */
    private static TreeOfLifeQuery knowingOnly(CladeView view) {
        return new TreeOfLifeQuery() {
            @Override
            public Optional<CladeView> getByName(CladeName name) {
                return view.subject().name().equals(name) ? Optional.of(view) : Optional.empty();
            }

            @Override
            public Optional<CladeView> outline(CladeName name) {
                throw new AssertionError("outline is not read by a clade page");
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
    }

    @Test
    void tree_anEmptyDatabasesBareRoot_isNotLinked() {
        CladeReferenceTestEntitySource references = nte.getNamed(CladeReferenceTestEntitySource.class);
        references.delete(references.entityStream().map(CladeReference::id).collect(Collectors.toSet()));
        CladeInfoTestEntitySource clades = nte.getNamed(CladeInfoTestEntitySource.class);
        clades.delete(clades.entityStream().map(CladeInfo::name).collect(Collectors.toSet()));
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller().tree(model);

        assertThat(view).isEqualTo("clades/tree");
        assertThat(((TreeOfLifeQuery.CladeTreeNode) model.get("root")).name()).isEqualTo(CladeName.of("life"));
        assertThat(model.get("rootLinked")).isEqualTo(false);
        assertThat(reads).containsOnly("TreeOfLifeQuery.tree", "TreeOfLifeQuery.outline");
    }

    @Test
    void tree_aRootWithAPage_isLinked() {
        ExtendedModelMap model = new ExtendedModelMap();

        controller().tree(model);

        assertThat(((TreeOfLifeQuery.CladeTreeNode) model.get("root")).name()).isEqualTo(CladeName.of("eukaryota"));
        assertThat(model.get("rootLinked")).isEqualTo(true);
        assertThat(reads).containsOnly("TreeOfLifeQuery.tree", "TreeOfLifeQuery.outline");
    }

    @Test
    void insecta_redirectsToTheInsectOrders() {
        String view = controller().detail(CladeName.of("insecta"), new MockHttpServletResponse(), new ExtendedModelMap());

        assertThat(view).isEqualTo("redirect:/insects/orders");
        assertThat(nte.counts().violationsUnder("CladesController.detail")).isEmpty();
        assertThat(reads).isEmpty();
    }
}
