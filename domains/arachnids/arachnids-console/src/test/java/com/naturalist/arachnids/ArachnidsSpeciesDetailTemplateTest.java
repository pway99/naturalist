package com.naturalist.arachnids;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.output.StringOutput;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The species page shows a spider as an arachnid, not an insect: its clade trail runs through Arachnida, it
 * states how the spider hunts, it carries the photo as a tile, and it has no life-stages plate.
 */
@WebMvcTest
class ArachnidsSpeciesDetailTemplateTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    private static final String PHOTO = "/photos/019b2a00-3001-7000-8000-000000003001";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_showsHuntingStrategyCladeAndPhotoTile() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Green Crab Spider")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Hunting strategy")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Ambush")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Arachnida")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("src=\"" + PHOTO + "/tile\"")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("href=\"" + PHOTO + "\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString("Life Stages"))))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/clades/arachnida\"")));
    }

    @Test
    void speciesPage_breadcrumbClimbsTheRankChain() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/orders/araneae\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/families/thomisidae\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/genera/misumessus\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("<strong>oblongus</strong>")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("href=\"/eol/pages/27210476\"")));
    }

    @Test
    void speciesAndGenus_withAnEolPage_linkToTheFactsOnThatPage() {
        ArachnidSpecies species = database.getNamed(ArachnidSpeciesTestEntitySource.class).entityStream()
                .findFirst().orElseThrow().withEolPage(EolPageId.of("1253632"));
        ArachnidGenus genus = database.getNamed(ArachnidGenusTestEntitySource.class).entityStream()
                .findFirst().orElseThrow().withEolPage(EolPageId.of("61349"));
        StringOutput speciesPage = new StringOutput();
        StringOutput genusPage = new StringOutput();

        ConsoleSliceTemplates.create().render("arachnids/detail.jte", Map.of("species", species), speciesPage);
        ConsoleSliceTemplates.create().render("arachnids/genera/detail.jte", Map.of("genus", genus), genusPage);

        assertThat(speciesPage.toString()).contains("href=\"/eol/pages/1253632\"").doesNotContain("/eol/lookup");
        assertThat(genusPage.toString()).contains("href=\"/eol/pages/61349\"").doesNotContain("/eol/lookup");
    }

    @Test
    void speciesPage_cladeTrailLinksSharedAncestorsWhereInsectsDoes() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/insects/clades/eukaryota\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/insects/clades/animalia\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/insects/clades/arthropoda\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/clades/arachnida\"")));
    }

    @Test
    void genusPage_takesItsFamilysStrategyAndListsItsSpecies() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/genera/misumessus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Ambush")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/misumessus-oblongus\"")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("href=\"/eol/pages/25636292\"")));
    }

    @Test
    void unknownSpecies_isTheNotFoundPage() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/no-such-spider"))
                .andExpect(MockMvcResultMatchers.status().isNotFound())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Not in the catalog")));
    }

    @Test
    void speciesList_linksTheSpecies() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/misumessus-oblongus\"")));
    }
}
