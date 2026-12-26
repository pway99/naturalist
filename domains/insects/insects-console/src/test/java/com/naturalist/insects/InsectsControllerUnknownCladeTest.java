package com.naturalist.insects;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.clades.CladeName;
import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.identification.IdentificationTestContext;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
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
    /** A clade the tree of life does not hold. */
    private static final CladeName UNKNOWN = CladeName.of("no-such-clade");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext libraryContext = LibraryTestContext.create(nte);

    @TempDir
    Path imageRoot;

    private InsectsController controller() {
        return controller(CladesTestContext.create(nte).treeOfLifeQuery());
    }

    private InsectsController controller(TreeOfLifeQuery treeOfLifeQuery) {
        FilesystemImageStore imageStore = new FilesystemImageStore(imageRoot, Resilience.noOp());
        InsectsTestContext context = InsectsTestContext.create(nte, imageStore);
        return new InsectsController(context.insectQuery(), context.insectViewQuery(), context.insectCommand(),
                treeOfLifeQuery, libraryContext.glossaryTermQuery(),
                EcologyTestContext.recordingJournalQuery(nte),
                IdentificationTestContext.create(nte, imageStore).rankPhotoQuery());
    }

    @Test
    void orderPage_rendersWithNoTrail_whenItsAnchorCladeIsUnknown() {
        InsectOrderTestEntitySource orders = nte.getNamed(InsectOrderTestEntitySource.class);
        orders.update(orders.getByName(InsectOrderName.of("lepidoptera")).orElseThrow().withPlacedIn(UNKNOWN));
        ExtendedModelMap model = new ExtendedModelMap();
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = controller().orderDetail(InsectOrderName.of("lepidoptera"), null, 0,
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

        String view = controller().cladeDetail(UNKNOWN, response, model);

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
