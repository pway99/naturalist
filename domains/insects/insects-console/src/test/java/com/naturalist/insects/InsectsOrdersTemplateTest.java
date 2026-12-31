package com.naturalist.insects;

import com.naturalist.catalog.DisplayName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.taxonomy.ScientificName;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class InsectsOrdersTemplateTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void orders_rendersWithoutError() {
        Page<InsectOrderInfo> orderPage = nte.getNamed(InsectOrderTestEntitySource.class)
                .pageOf(PageRequest.console(0));
        List<InsectViews.RankCard> cards = orderPage.content().stream()
                .map(o -> new InsectViews.RankCard(o.name(), DisplayName.of(o.displayName()),
                        ScientificName.of(NamedValues.value(o.order())), null, null,
                        InsectEntityCollections.ImageCollection.empty()))
                .toList();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/orders.jte",
                Map.of("cards", new Page<>(cards, orderPage.pageNumber(), orderPage.pageSize(),
                        orderPage.pagesAheadKnown(), orderPage.moreBeyondLookahead())),
                output);

        assertThat(output.toString()).isNotBlank();
    }

    @Test
    void order_rendersWithoutError() {
        InsectOrderInfo anyOrder = nte.getNamed(InsectOrderTestEntitySource.class).entityStream()
                .findFirst().orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/order.jte",
                Map.of(
                        "page", orderPage(anyOrder, List.of()),
                        "descriptionPreschool", "p",
                        "descriptionElementary", "e",
                        "descriptionSecondary", "s",
                        "descriptionUniversity", "u"),
                output);

        assertThat(output.toString()).isNotBlank();
    }

    @Test
    void order_rendersChildFamilyCardFromPermit() {
        InsectFamilyInfo anyFamily = nte.getNamed(InsectFamilyTestEntitySource.class).entityStream()
                .findFirst().orElseThrow();
        InsectOrderInfo order = nte.getNamed(InsectOrderTestEntitySource.class)
                .getByName(anyFamily.orderName()).orElseThrow();
        InsectTaxon familyChild = InsectFamily.of(
                anyFamily,
                InsectEntityCollections.ImageCollection.empty());
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/order.jte",
                Map.of(
                        "page", orderPage(order, List.of(familyChild)),
                        "descriptionPreschool", "p",
                        "descriptionElementary", "e",
                        "descriptionSecondary", "s",
                        "descriptionUniversity", "u"),
                output);

        String familyDisplayName = anyFamily.displayName();
        assertThat(output.toString()).contains(familyDisplayName);
        assertThat(output.toString()).contains("/insects/families/" + NamedValues.value(anyFamily.name()));
    }

    private static InsectViews.RankPage orderPage(InsectOrderInfo order, List<InsectTaxon> children) {
        return InsectViews.RankPage.anonymous(Insect.empty()
                .withOrder(InsectOrder.of(order))
                .withChildren(children));
    }
}
