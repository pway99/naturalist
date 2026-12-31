package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import com.naturalist.authority.eol.traits.EolTermName;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.authority.eol.traits.EolTrait;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.authority.eol.traits.EolTraitTestEntitySource;
import com.naturalist.authority.eol.traits.EolTraitValue;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Pages;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Resources;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Terms;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The EOL browser over the seed slice. Pages are read whole through the controller, so a fact without its
 * attribution, or a miss that is not counted, shows here.
 */
@WebMvcTest
class EolControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = EolControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void taxon_apisMellifera_showsNameLineageAndFactsWithAttribution() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.ApisMellifera)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Apis mellifera")))
                .andExpect(content().string(containsString("species")))
                .andExpect(content().string(containsString("href=\"/eol/pages/1\"")))
                .andExpect(content().string(containsString("Facts from EOL TraitBank")))
                .andExpect(content().string(containsString("https://eol.org/records/")))
                .andExpect(content().string(containsString("https://eol.org/pages/1045608")))
                .andExpect(content().string(containsString("rel=\"license external\"")));
    }

    @Test
    void taxon_apisMellifera_keepsTheCataloguesCladeAndRankRows_linkingBackToOurCladePages() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.ApisMellifera)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"context-bar\"")))
                .andExpect(content().string(containsString("Tree of life")))
                .andExpect(content().string(containsString("href=\"/insects/clades/insecta\"")))
                .andExpect(content().string(containsString("href=\"/insects/clades/anthophila\"")))
                .andExpect(content().string(containsString("<span class=\"breadcrumb-rank\">Kingdom</span>")))
                .andExpect(content().string(containsString("<span class=\"breadcrumb-rank\">Order</span>")));
    }

    @Test
    void taxon_eolLinksOpenInANewTab() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.ApisMellifera)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("target=\"_blank\" rel=\"external noopener\">This page on eol.org")));
    }

    @Test
    void taxon_life_hasNoFacts_saysSo() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(PageIds.Life)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Life")))
                .andExpect(content().string(containsString("EOL TraitBank holds no facts for this taxon.")));
    }

    @Test
    void taxon_danaus_marksInheritedFacts() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.DanausPlexippus)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("inherited from")))
                .andExpect(content().string(containsString("href=\"/eol/pages/" + NamedValues.value(Pages.Endopterygota) + "\"")));
    }

    @Test
    void taxon_pageIdNotANumber_isNotFound_countedAtInfo() throws Exception {
        mockMvc.perform(get("/eol/pages/not-a-number"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("No EOL page")));

        assertThat(database.counts().violations("EolController.taxon.pageId")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("EolController.taxon.taxonFound")).as("no lookup ran").isEmpty();
    }

    @Test
    void taxon_unknownPageId_isNotFound_countedAtInfo() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.NotFound)))
                .andExpect(status().isNotFound());

        assertThat(database.counts().violations("EolController.taxon.taxonFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    /** A record about a page the hierarchy does not hold; the sample has none, so this one is test code, not EOL data. */
    private static void recordOutsideTheHierarchy() {
        database.getNamed(EolTraitTestEntitySource.class).insert(new EolTrait(
                EolTraitName.fromTraitPk("R999-PK900000001"), Pages.OutsideTheHierarchy,
                Resources.PaleobiologyDatabase.name, Terms.GeographicDistribution.uri,
                EolTraitValue.Literal.of("California"), "Aristolochia californica", null, null, null, null, null, null,
                null, null, Set.of(), Set.of(), Set.of(), List.of()));
    }

    /** EOL keeps facts under pages its hierarchy does not hold (the bird orders, say): the page shows the facts alone. */
    @Test
    void taxon_pageOutsideTheHierarchy_showsItsFacts_andTheNameItsSourcesUse() throws Exception {
        recordOutsideTheHierarchy();

        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.OutsideTheHierarchy)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("EOL page 596608")))
                .andExpect(content().string(containsString("Aristolochia californica")))
                .andExpect(content().string(containsString("https://eol.org/pages/596608")))
                .andExpect(content().string(containsString("geographic distribution")))
                .andExpect(content().string(containsString("https://eol.org/records/")))
                .andExpect(content().string(not(containsString("class=\"context-bar\""))));

        assertThat(database.counts().violations("EolController.taxon.taxonFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void facts_pageOutsideTheHierarchy_listsThem() throws Exception {
        recordOutsideTheHierarchy();

        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.OutsideTheHierarchy) + "/traits/"
                + NamedValues.value(EolTermName.forUri(EolTermUri.of("http://eol.org/schema/terms/Present")))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("EOL page 596608")))
                .andExpect(content().string(containsString("record ↗")));
    }

    @Test
    void facts_unknownPage_isNotFound_countedAtInfo() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.NotFound) + "/traits/"
                + NamedValues.value(Terms.FirstAppearance.name)))
                .andExpect(status().isNotFound());

        assertThat(database.counts().violations("EolController.facts.factsFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void facts_firstAppearanceOnApis_listsEveryFactWithItsAttribution() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.ApisMellifera) + "/traits/"
                + NamedValues.value(Terms.FirstAppearance.name)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Apis mellifera")))
                .andExpect(content().string(containsString("https://eol.org/records/07c1fd53bbb7eb438c61080213d7dda5")));
    }

    @Test
    void facts_danausDevelopmentalMode_showsInheritedFactsWithTheirAttribution() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.DanausPlexippus) + "/traits/"
                + NamedValues.value(EolTermName.forUri(Terms.DevelopmentalMode.uri))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("inherited from")))
                .andExpect(content().string(containsString("record ↗")));
    }

    @Test
    void facts_unknownTerm_isNotFound_countedAtInfo() throws Exception {
        mockMvc.perform(get("/eol/pages/" + NamedValues.value(Pages.ApisMellifera) + "/traits/" + NamedValues.value(Terms.NotFound.name)))
                .andExpect(status().isNotFound());

        assertThat(database.counts().violations("EolController.facts.termFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void lookup_apisMellifera_redirectsToItsPage() throws Exception {
        mockMvc.perform(get("/eol/lookup").param("name", "Apis mellifera").param("rank", "species"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/eol/pages/" + NamedValues.value(Pages.ApisMellifera)));
    }

    /** The form always sends a rank; left blank, it narrows nothing. */
    @Test
    void lookup_blankRankFromTheForm_matchesAnyRank() throws Exception {
        mockMvc.perform(get("/eol/lookup").param("name", "Apis mellifera").param("rank", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/eol/pages/" + NamedValues.value(Pages.ApisMellifera)));
    }

    @Test
    void lookup_noMatch_isNotFound_countedAtInfo() throws Exception {
        mockMvc.perform(get("/eol/lookup").param("name", "Unobtainium vulgaris"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("EOL has no taxon named")));

        assertThat(database.counts().violations("EolController.lookup.matchFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void lookup_blankName_isNotFound_countedAtInfo_withoutALookup() throws Exception {
        mockMvc.perform(get("/eol/lookup").param("name", " "))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Enter a scientific name")));

        assertThat(database.counts().violations("EolController.lookup.name")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("EolController.lookup.matchFound")).isEmpty();
    }

    @Test
    void resources_listsTheSampleResourcesWithTheirLicences() throws Exception {
        mockMvc.perform(get("/eol/resources"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/eol/resources/" + NamedValues.value(Resources.PaleobiologyDatabase.name))))
                .andExpect(content().string(containsString("CC")));
    }

    @Test
    void resource_paleobiologyDatabase_linksToEol() throws Exception {
        mockMvc.perform(get("/eol/resources/" + NamedValues.value(Resources.PaleobiologyDatabase.name)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("https://eol.org/resources/452")));
    }

    @Test
    void resource_unknown_isNotFound_countedAtInfo() throws Exception {
        mockMvc.perform(get("/eol/resources/" + NamedValues.value(Resources.NotFound.name)))
                .andExpect(status().isNotFound());

        assertThat(database.counts().violations("EolController.resource.resourceFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void index_showsBothReleasesAndTheLookup() throws Exception {
        mockMvc.perform(get("/eol"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dynamic Hierarchy")))
                .andExpect(content().string(containsString("snapshot")))
                .andExpect(content().string(containsString("action=\"/eol/lookup\"")))
                .andExpect(content().string(not(containsString("none imported"))));
    }
}
