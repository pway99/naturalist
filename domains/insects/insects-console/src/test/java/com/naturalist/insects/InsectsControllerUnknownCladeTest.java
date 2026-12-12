package com.naturalist.insects;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.NoOpVisionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A rank page whose anchor clade the tree of life does not know still renders, with no clade trail, and the
 * miss is counted at WARN (Pat: count it and carry on). A clade page the tree does not know is not found.
 */
class InsectsControllerUnknownCladeTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext libraryContext = LibraryTestContext.create(nte);

    @TempDir
    Path imageRoot;

    /** A clade catalog that knows no clade; its tree is never asked for by these pages. */
    private static final TreeOfLifeQuery NO_CLADES = new TreeOfLifeQuery() {
        @Override
        public Optional<CladeView> getByName(CladeName name) {
            return Optional.empty();
        }

        @Override
        public Optional<CladeView> outline(CladeName name) {
            return Optional.empty();
        }

        @Override
        public List<CladeStep> ancestry(CladeName name) {
            return List.of();
        }

        @Override
        public CladeView outlineOf(EolLineage lineage) {
            throw new AssertionError("outlineOf is read only by EOL's taxon pages");
        }

        @Override
        public CladeTreeNode tree() {
            // the rank row reads the tree for its menus across to the other catalogues; a tree that knows no clade offers none
            return CladeTreeNode.of(CladeName.of("life"), "Life", Optional.empty(), List.of());
        }
    };

    private InsectsController controller() {
        return controller(NO_CLADES);
    }

    private InsectsController controller(TreeOfLifeQuery treeOfLifeQuery) {
        FilesystemImageStore imageStore = new FilesystemImageStore(imageRoot, Resilience.noOp());
        InsectsTestContext context = InsectsTestContext.create(nte, imageStore, Resilience.noOp(),
                IdentificationBudget.noOp(), new NoOpVisionService(), InsectsTestContext.noOpAuthority());
        return new InsectsController(context.insectQuery(), context.insectViewQuery(), context.insectCommand(),
                treeOfLifeQuery, libraryContext.glossaryTermQuery(), imageStore);
    }

    @Test
    void orderPage_rendersWithNoTrail_whenItsAnchorCladeIsUnknown() {
        ExtendedModelMap model = new ExtendedModelMap();
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = controller().orderDetail(InsectOrderName.of("lepidoptera"), null,
                new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("insects/order");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(model.get("cladeTrail")).isNull();
        assertThat(nte.counts().violations("InsectsController.cladeTrail.anchorClade")).hasSize(1);
    }

    @Test
    void cladePage_isNotFound_whenTheTreeOfLifeDoesNotKnowIt() {
        ExtendedModelMap model = new ExtendedModelMap();
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = controller().cladeDetail(CladeName.of("lepidoptera"), response, model);

        assertThat(view).isEqualTo("insects/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(nte.counts().violations("InsectsController.cladeDetail.knownSlug")).hasSize(1);
    }

    @Test
    void cladePage_isNotFound_whenTheTreeHandsAMalformedView() {
        CladeStep subject = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("lepidoptera"), "Lepidoptera", null, null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        TreeOfLifeQuery malformed = new TreeOfLifeQuery() {
            @Override
            public Optional<CladeView> getByName(CladeName name) {
                return Optional.of(new CladeView(subject, List.of(), List.of(), null));
            }

            @Override
            public Optional<CladeView> outline(CladeName name) {
                return getByName(name);
            }

            @Override
            public List<CladeStep> ancestry(CladeName name) {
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
        ExtendedModelMap model = new ExtendedModelMap();
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = controller(malformed).cladeDetail(CladeName.of("lepidoptera"), response, model);

        assertThat(view).isEqualTo("insects/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(nte.counts().violationsUnder("InsectsController.cladeDetail.clade")).isNotEmpty();
    }
}
