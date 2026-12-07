package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The spiders live in the arachnids domain: the insects catalog no longer holds the Araneae order or the green
 * crab spider, so their old insects pages answer the same 404 as any name the catalog does not hold.
 */
@WebMvcTest
class InsectsSpiderGoneWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void araneaeOrderPage_isNotFound() throws Exception {
        mockMvc.perform(get("/insects/orders/araneae")).andExpect(status().isNotFound());
    }

    @Test
    void greenCrabSpiderPage_isNotFound() throws Exception {
        mockMvc.perform(get("/insects/misumessus-oblongus")).andExpect(status().isNotFound());
    }
}
