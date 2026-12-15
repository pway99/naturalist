package com.naturalist.console.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartResolver;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * With every advice loaded (the journal's and the zones'), a request over the multipart caps gets the too-large page
 * of the area it was sent to: the zone's resolver must not starve the journal's advice, nor the other way round.
 */
@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@Import(UploadTooLargeWebMvcTest.OverTheCap.class)
class UploadTooLargeWebMvcTest {

    private static final SimpleGrantedAuthority NATURALIST = new SimpleGrantedAuthority("ROLE_NATURALIST");
    private static final SimpleGrantedAuthority VERIFIED = new SimpleGrantedAuthority(NaturalistPrincipal.VERIFIED);

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @TestConfiguration
    static class OverTheCap {
        /** Refuses every multipart body the way the container does when it is over the caps. */
        @Bean(name = "multipartResolver")
        MultipartResolver multipartResolver() {
            return new MultipartResolver() {
                @Override
                public boolean isMultipart(HttpServletRequest request) {
                    return true;
                }

                @Override
                public MultipartHttpServletRequest resolveMultipart(HttpServletRequest request) {
                    throw new MaxUploadSizeExceededException(100L * 1024 * 1024);
                }

                @Override
                public void cleanupMultipart(MultipartHttpServletRequest request) {
                }
            };
        }
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void aJournalUpload_overTheCap_getsTheJournalsPage() throws Exception {
        mockMvc.perform(post("/journal/sightings/new").contentType(MediaType.MULTIPART_FORM_DATA).with(csrf())
                .with(user("naturalist").authorities(NATURALIST, VERIFIED)))
                .andExpect(status().isContentTooLarge())
                .andExpect(content().string(containsString("Back to your journal")))
                .andExpect(content().string(not(containsString("Back to your zones"))));
    }

    @Test
    void aZoneUpload_overTheCap_getsTheZonesPage() throws Exception {
        mockMvc.perform(post("/zones/new").contentType(MediaType.MULTIPART_FORM_DATA).with(csrf())
                .with(user("naturalist").authorities(NATURALIST, VERIFIED)))
                .andExpect(status().isContentTooLarge())
                .andExpect(content().string(containsString("Send fewer photos at once")))
                .andExpect(content().string(containsString("Back to your zones")))
                .andExpect(content().string(not(containsString("Back to your journal"))));
    }
}
