package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/**
 * The species page shows a spider as an arachnid, not an insect: its clade trail runs through Arachnida, it
 * states how the spider hunts, it carries the photo as a tile, and it has no life-stages plate.
 */
@WebMvcTest
class ArachnidsSpeciesDetailTemplateTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    private static final String PHOTO = "019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg";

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
                        Matchers.containsString("src=\"/arachnids/images/tile/" + PHOTO + "\"")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("href=\"/arachnids/images/" + PHOTO + "\"")))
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
                        Matchers.containsString("href=\"/eol/lookup?name=Misumessus+oblongus&amp;rank=species\"")));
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
                        Matchers.containsString("href=\"/eol/lookup?name=Misumessus&amp;rank=genus\"")));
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
