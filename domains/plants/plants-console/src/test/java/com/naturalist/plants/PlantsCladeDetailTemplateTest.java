package com.naturalist.plants;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke test for {@code plants/clades/detail.jte} — a clade's page: the orders placed
 * directly at it, with the breadcrumb dropdowns providing tree navigation.
 */
class PlantsCladeDetailTemplateTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final CladesTestContext clades = CladesTestContext.create(nte);

    @Test
    void cladeDetail_showsDirectOrdersAndBreadcrumbDropdowns() {
        // Superasterids is the "both" case: Caryophyllales is placed directly on it, and it
        // still branches into a narrower Asterids clade reachable from the breadcrumb dropdown.
        PlantOrder caryophyllales = nte.getNamed(PlantOrderTestEntitySource.class).entityStream()
                .filter(o -> NamedValues.value(o.name()).equals("caryophyllales"))
                .findFirst().orElseThrow();
        CladeView superasterids = clades.treeOfLifeQuery().getByName(CladeName.of("superasterids")).orElseThrow();
        List<CladeStep> steps = new ArrayList<>(superasterids.ancestry());
        steps.add(superasterids.subject());

        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("plants/clades/detail.jte", Map.of(
                        "clade", superasterids.subject(),
                        "orders", List.of(caryophyllales),
                        "childClades", superasterids.children(),
                        "cladeTrail", new PlantCladeTrail(steps, List.of(), superasterids.narrower(), CladeName.of("superasterids"))),
                output);

        String html = output.toString();
        // The order placed directly here links into the order catalog.
        assertThat(html).contains("href=\"/plants/orders/caryophyllales\"");
        // The narrower clades are presented on the page like the orders, linking deeper.
        assertThat(html).contains("Clades within Superasterids");
        assertThat(html).contains("href=\"/plants/clades/asterids\"");
        // The current clade is the bold, non-linked breadcrumb node.
        assertThat(html).contains("clade-trail-current");
        assertThat(html).contains("<strong>Superasterids</strong>");
    }
}
