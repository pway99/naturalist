package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolTestContext;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import com.naturalist.authority.eol.traits.EolAttribution;
import com.naturalist.authority.eol.traits.EolLicence;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolTerm;
import com.naturalist.authority.eol.traits.EolTermName;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.authority.eol.traits.EolTrait;
import com.naturalist.authority.eol.traits.EolTraitValue;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Terms;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Traits;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The fact and attribution templates, for the cases the seed slice does not hold. */
class EolConsoleTemplateTest {

    private static final EolTermUri MILLIMETRE = EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000016");

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static String render(String template, Map<String, Object> params) {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(template, params, output);
        return output.toString();
    }

    private EolTrait apisDistribution() {
        return EolTestContext.create(nte).traits().traits().getByName(Traits.ApisDistribution.name).orElseThrow();
    }

    private static EolTrait withValue(EolTrait trait, EolTraitValue value) {
        return new EolTrait(trait.name(), trait.page(), trait.resource(), trait.predicate(), value,
                trait.scientificName(), trait.source(), trait.citation(), trait.method(), trait.remarks(), "1",
                trait.sex(), trait.lifeStage(), trait.statisticalMethod(), trait.compilers(), trait.contributors(),
                trait.determinedBy(), trait.metadata());
    }

    private static EolAttribution attribution(EolTrait trait, EolLicence licence) {
        return new EolAttribution(trait.name(), trait.resource(), "American Insects", null, licence, null,
                Eol.recordLink(trait.traitPk()), List.of());
    }

    private static String fact(EolTrait trait, EolNames names) {
        EolPageTraits.Entry entry = new EolPageTraits.Entry(trait, null, attribution(trait, EolLicence.CC_BY_4_0));
        return render("eol/fact.jte", Map.of("entry", entry, "names", names));
    }

    @Test
    void fact_termValue_showsItsLabel_elseItsUri() {
        EolTrait trait = withValue(apisDistribution(), EolTraitValue.TermValue.of(Terms.Habitat.uri));
        EolTerm habitat = new EolTerm(Terms.Habitat.name, Terms.Habitat.uri, "habitat", null, Set.of());

        assertThat(fact(trait, EolNames.of(Map.of(Terms.Habitat.uri, habitat), Map.of()))).contains("habitat");
        assertThat(fact(trait, EolNames.empty())).contains(NamedValues.value(Terms.Habitat.uri));
    }

    @Test
    void fact_measurement_showsTheValueInItsUnits_andTheSampleSize() {
        EolTrait trait = withValue(apisDistribution(),
                EolTraitValue.Measurement.of("12", MILLIMETRE, new BigDecimal("12"), MILLIMETRE));
        EolTerm millimetre = new EolTerm(EolTermName.forUri(MILLIMETRE), MILLIMETRE,
                "mm", null, Set.of());

        String html = fact(trait, EolNames.of(Map.of(MILLIMETRE, millimetre), Map.of()));

        assertThat(html).contains("12").contains("mm").contains("(sample size 1)");
    }

    @Test
    void fact_literal_showsItsText() {
        EolTrait trait = withValue(apisDistribution(), EolTraitValue.Literal.of("nests in hollow trees"));

        assertThat(fact(trait, EolNames.empty())).contains("nests in hollow trees");
    }

    @Test
    void fact_pageValue_linksThePageByItsName_elseByItsId() {
        EolTaxon metazoa = EolTestContext.create(nte).hierarchy().taxa().byPageId(PageIds.Metazoa).orElseThrow();
        EolTrait trait = withValue(apisDistribution(), EolTraitValue.PageValue.of(PageIds.Metazoa));

        assertThat(fact(trait, EolNames.of(Map.of(), Map.of(PageIds.Metazoa, metazoa))))
                .contains("href=\"/eol/pages/1\"").contains("Metazoa");
        assertThat(fact(trait, EolNames.empty())).contains("page 1");
    }

    /** A fact whose source states no licence is shown, saying so, with no deed to link. */
    @Test
    void attribution_unknownLicence_saysNotStated_andLinksNoDeed() {
        EolTrait trait = apisDistribution();

        String html = render("eol/attribution.jte",
                Map.of("attribution", attribution(trait, EolLicence.UNKNOWN)));

        assertThat(html).contains("licence not stated by EOL").doesNotContain("creativecommons.org")
                .contains("https://eol.org/records/" + trait.traitPk());
    }

    @Test
    void attribution_ccBy_linksTheDeed() {
        String html = render("eol/attribution.jte",
                Map.of("attribution", attribution(apisDistribution(), EolLicence.CC_BY_4_0)));

        assertThat(html).contains("CC BY 4.0").contains("https://creativecommons.org/licenses/by/4.0/");
    }
}
