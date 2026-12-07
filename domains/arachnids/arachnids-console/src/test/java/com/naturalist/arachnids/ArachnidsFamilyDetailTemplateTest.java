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

/** The family page states the family's hunting strategy and lists its genera only when it has some. */
@WebMvcTest
class ArachnidsFamilyDetailTemplateTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void familyWithoutGenera_showsItsStrategyAndNoGeneraSection() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/families/lycosidae"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("wolf spiders")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Active pursuit")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString("Genera in this family"))));
    }

    @Test
    void familyWithAGenus_listsIt() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/families/thomisidae"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Ambush")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Genera in this family")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/genera/misumessus\"")));
    }

    @Test
    void familyList_linksEveryFamily() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/families"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/families/thomisidae\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/families/lycosidae\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/families/araneidae\"")));
    }

    @Test
    void unknownFamily_isTheNotFoundPage() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/families/no-such-family"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }
}
