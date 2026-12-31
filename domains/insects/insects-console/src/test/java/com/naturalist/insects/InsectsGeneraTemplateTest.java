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
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class InsectsGeneraTemplateTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void genera_rendersWithoutError() {
        Page<InsectGenusInfo> genusPage = nte.getNamed(InsectGenusTestEntitySource.class)
                .pageOf(PageRequest.console(0));
        Map<InsectFamilyName, InsectFamilyInfo> familyByName = nte.getNamed(InsectFamilyTestEntitySource.class)
                .entityStream().collect(Collectors.toMap(InsectFamilyInfo::name, f -> f));
        List<InsectViews.RankCard> cards = genusPage.content().stream()
                .map(g -> {
                    InsectFamilyInfo family = familyByName.get(g.familyName());
                    return new InsectViews.RankCard(g.name(), DisplayName.of(g.displayName()),
                            ScientificName.of(NamedValues.value(g.genus())), g.familyName(),
                            family != null ? NamedValues.value(family.family()) : NamedValues.value(g.familyName()),
                            InsectEntityCollections.ImageCollection.empty());
                })
                .toList();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/genera.jte",
                Map.of("cards", new Page<>(cards, genusPage.pageNumber(), genusPage.pageSize(),
                        genusPage.pagesAheadKnown(), genusPage.moreBeyondLookahead())),
                output);

        assertThat(output.toString()).isNotBlank();
    }

    @Test
    void genus_rendersWithoutError() {
        InsectOrderTestEntitySource orderSource = nte.getNamed(InsectOrderTestEntitySource.class);
        InsectGenusTestEntitySource genusSource = nte.getNamed(InsectGenusTestEntitySource.class);
        InsectGenusInfo anyGenus = genusSource.entityStream().findFirst().orElseThrow();
        InsectFamilyInfo family = nte.getNamed(InsectFamilyTestEntitySource.class)
                .getByName(anyGenus.familyName()).orElseThrow();
        InsectOrderInfo order = orderSource.getByName(family.orderName()).orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/genus.jte",
                Map.of(
                        "page", genusPage(anyGenus, family, order, List.of()),
                        "descriptionPreschool", "p",
                        "descriptionElementary", "e",
                        "descriptionSecondary", "s",
                        "descriptionUniversity", "u"),
                output);

        assertThat(output.toString()).isNotBlank()
                .contains("href=\"/eol/pages/" + NamedValues.value(anyGenus.eolPage()) + "\"")
                .doesNotContain("/eol/lookup");
    }

    @Test
    void genus_rendersChildSpeciesCardFromPermit() {
        InsectOrderTestEntitySource orderSource = nte.getNamed(InsectOrderTestEntitySource.class);
        InsectSpeciesInfo anySpecies = nte.getNamed(InsectSpeciesTestEntitySource.class).entityStream()
                .findFirst().orElseThrow();
        InsectGenusInfo genus = nte.getNamed(InsectGenusTestEntitySource.class)
                .getByName(anySpecies.genusName()).orElseThrow();
        InsectFamilyInfo family = nte.getNamed(InsectFamilyTestEntitySource.class)
                .getByName(genus.familyName()).orElseThrow();
        InsectOrderInfo order = orderSource.getByName(family.orderName()).orElseThrow();
        InsectTaxon speciesChild = InsectSpecies.of(
                anySpecies,
                InsectEntityCollections.ImageCollection.empty());
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/genus.jte",
                Map.of(
                        "page", genusPage(genus, family, order, List.of(speciesChild)),
                        "descriptionPreschool", "p",
                        "descriptionElementary", "e",
                        "descriptionSecondary", "s",
                        "descriptionUniversity", "u"),
                output);

        String speciesDisplayName = anySpecies.displayName();
        assertThat(output.toString()).contains(speciesDisplayName);
        assertThat(output.toString()).contains("/insects/" + NamedValues.value(anySpecies.name()));
    }

    private static InsectViews.RankPage genusPage(InsectGenusInfo genus, InsectFamilyInfo family, InsectOrderInfo order,
                                                  List<InsectTaxon> children) {
        return InsectViews.RankPage.anonymous(Insect.empty()
                .withOrder(InsectOrder.of(order))
                .withFamily(InsectFamily.of(family))
                .withGenus(InsectGenus.of(genus))
                .withChildren(children));
    }
}
