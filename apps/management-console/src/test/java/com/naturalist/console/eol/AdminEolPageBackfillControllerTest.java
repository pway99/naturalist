package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyReleaseTestEntitySource;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.InsectCommand;
import com.naturalist.insects.InsectOrderInfo;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The backfill's button: it returns to the catalog page with what the backfill did, or why it could not start. */
class AdminEolPageBackfillControllerTest {

    private static final InsectOrderName HYMENOPTERA = InsectOrderName.of("hymenoptera");

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    @BeforeEach
    void aRankLacksItsPage() {
        InsectOrderInfo order = nte.get(InsectQuery.class).orders().getByName(HYMENOPTERA).orElseThrow();
        nte.get(InsectCommand.class).orders().update(order.withEolPage(null));
    }

    @Test
    void backfill_noReleaseImported_redirectsWithNotice() {
        assertThat(nte.getNamed(EolHierarchyReleaseTestEntitySource.class).delete(Set.of(EolReleaseName.of("dh-3-2"))))
                .isEqualTo(1);

        String view = controller().backfill(redirect);

        assertThat(view).isEqualTo("redirect:/admin/catalog");
        assertThat(redirect.getFlashAttributes()).isEqualTo(Map.of("backfill",
                "No usable EOL hierarchy release is imported, so no page was written."));
        assertThat(nte.counts().violations("AdminEolPageBackfillController.backfill.currentRelease")).hasSize(1)
                .extracting(ObserverCount::level).containsOnly("info");
        assertThat(pageOfHymenoptera()).isNull();
    }

    @Test
    void backfill_aReleaseImported_redirectsWithWhatItDid() {
        String view = controller().backfill(redirect);

        assertThat(view).isEqualTo("redirect:/admin/catalog");
        assertThat(redirect.getFlashAttributes()).isEqualTo(Map.of("backfill",
                "1 pages written, 0 ranks EOL does not place, 0 pages another rank holds, 0 writes failed."));
        assertThat(pageOfHymenoptera()).isEqualTo(EolPageId.of("648"));
    }

    private EolPageId pageOfHymenoptera() {
        return nte.get(InsectQuery.class).orders().getByName(HYMENOPTERA).orElseThrow().eolPage();
    }

    private AdminEolPageBackfillController controller() {
        EolHierarchyQuery hierarchy = nte.get(EolHierarchyQuery.class);
        return new AdminEolPageBackfillController(new EolPageBackfill(hierarchy,
                List.of(new InsectRankPages(nte.get(InsectQuery.class), nte.get(InsectCommand.class)))), hierarchy);
    }
}
