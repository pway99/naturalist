package com.naturalist.zone.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.observability.ObserverCounts;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A request over the multipart caps is refused while the dispatcher resolves the body, before any controller is
 * chosen. The resolver here refuses the way the container does, so the answer proves the advice catches it there.
 */
@WebMvcTest
@Import(ZoneUploadTooLargeTest.OverTheCap.class)
class ZoneUploadTooLargeTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ZonesControllerTestConfig.DATABASE;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Autowired
    MockMvc mockMvc;

    @TestConfiguration
    static class OverTheCap {
        @Bean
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

    @Test
    void tooLargeUpload_is413() throws Exception {
        mockMvc.perform(post("/zones/new").contentType(MediaType.MULTIPART_FORM_DATA)
                .requestAttr("naturalist.currentNaturalistName", "patrick-way"))
                .andExpect(status().isContentTooLarge())
                .andExpect(content().string(containsString("Send fewer photos at once")))
                .andExpect(content().string(containsString("href=\"/zones\"")));

        assertThat(counts.violations("ZoneUploadAdvice.resolveException.requestWithinCap")).hasSize(1);
    }

    @Test
    void aPhotoPostToAZone_isAnsweredToo() throws Exception {
        mockMvc.perform(post("/zones/019b1beb-d900-7886-8348-4914a9e51501/photos")
                .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isContentTooLarge())
                .andExpect(content().string(containsString("Send fewer photos at once")));
    }

    @Test
    void aRequestOutsideZones_isLeftToSpringsOwnAnswer() throws Exception {
        mockMvc.perform(post("/elsewhere").contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isContentTooLarge())
                .andExpect(content().string(not(containsString("Send fewer photos at once"))));
        mockMvc.perform(post("/zonesish").contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isContentTooLarge())
                .andExpect(content().string(not(containsString("Send fewer photos at once"))));
    }
}
