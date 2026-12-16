package com.naturalist.console.auth;

import com.naturalist.ddd.NamedValues;
import com.naturalist.photos.TestPhotosIdentifiers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * {@code GET /photos/**} is open in the security chain, because the photo decides who sees it: an anonymous request
 * reaches {@code PhotosController} instead of being sent to the login page, and a private photo is answered with the
 * same 404 as a missing one. App-level (real security chain, mock-data doubles).
 */
@SpringBootTest
class PhotosRouteSecurityWebMvcTest {

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void privatePhoto_anonymous_reachesTheControllerAndIs404_neverTheLoginPage() throws Exception {
        String photo = "/photos/" + NamedValues.value(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id);

        mockMvc.perform(MockMvcRequestBuilders.get(photo))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
        mockMvc.perform(MockMvcRequestBuilders.get(photo + "/tile"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    void missingPhoto_anonymous_is404() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/photos/"
                        + NamedValues.value(TestPhotosIdentifiers.Photo.NotFound.id)))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }
}
