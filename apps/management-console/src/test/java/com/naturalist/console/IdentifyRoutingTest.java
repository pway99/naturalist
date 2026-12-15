package com.naturalist.console;

import com.naturalist.arachnids.ArachnidQuery;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.vision.Image;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.VisionExchange;
import com.naturalist.vision.VisionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A spider photo the model calls an insect lands in arachnids, end to end through the app: the shared identify page,
 * the pipeline, EOL's seed slice (which places Misumena vatia under Araneae in Arachnida, overruling the model's
 * Insecta), the arachnids receiver and its species page, which shows the routing note once. Only the model is faked;
 * the catalogue is the in-memory mock data, never the standing database.
 */
@SpringBootTest(properties = "naturalist.images.root=target/identify-routing-test/images")
class IdentifyRoutingTest {

    /** The spider called an insect: EOL's seed slice has Thomisidae, Misumena and Misumena vatia under Arachnida. */
    private static final String SPIDER_CALLED_INSECT = """
            {
              "outcome": "IDENTIFIED",
              "revealsAddress": false,
              "addressSeen": null,
              "kingdom": "Animalia",
              "class": "Insecta",
              "order": "Araneae",
              "family": "Thomisidae",
              "genus": "Misumena",
              "species": "Misumena vatia",
              "identifiedRank": "SPECIES",
              "commonName": "Goldenrod crab spider",
              "descriptionPreschool": "A white spider that hides on flowers.",
              "descriptionElementary": "It waits on a flower and grabs the insects that visit.",
              "descriptionSecondary": "A crab spider that ambushes pollinators and can change colour.",
              "descriptionUniversity": "A thomisid ambush predator of flower visitors.",
              "features": ["crab-like front legs"],
              "confidence": 0.9,
              "evidence": "Crab-like stance on a goldenrod head",
              "routingNote": "Spiders are arachnids, not insects: eight legs, two body parts"
            }
            """;

    @TestConfiguration
    static class SpiderCalledInsectVision {
        @Bean
        @Primary
        VisionService spiderCalledInsect() {
            return (Image image, ToolSchema tool, String systemPrompt) -> new VisionExchange() {
                @Override
                public ToolResult result() {
                    return new ToolResult(tool.name(), SPIDER_CALLED_INSECT);
                }

                @Override
                public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
                    throw new AssertionError("an arachnid identification takes no follow-up turn");
                }
            };
        }
    }

    @Autowired
    WebApplicationContext context;

    @Autowired
    ArachnidQuery arachnidQuery;

    @Autowired
    InsectQuery insectQuery;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void identify_spiderPhoto_landsInArachnids() throws Exception {
        MockMultipartFile photo = new MockMultipartFile("image", "spider.jpg", "image/jpeg", jpeg());

        MvcResult landed = mockMvc.perform(multipart("/identify").file(photo)
                .param("target", "the white spider on the goldenrod")
                .with(csrf())
                .with(authentication(naturalistWithVision())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/arachnids/misumena-vatia"))
                .andReturn();

        mockMvc.perform(get("/arachnids/misumena-vatia").flashAttrs(landed.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("From the identifier (model-written):")))
                .andExpect(content().string(containsString("Spiders are arachnids, not insects")))
                .andExpect(content().string(containsString("/arachnids/images/")));

        assertThat(arachnidQuery.images().forParentName(ArachnidSpeciesName.of("misumena-vatia")).stream().toList())
                .as("the photo is kept on the arachnid species").hasSize(1);
        assertThat(insectQuery.families().getByName(InsectFamilyName.of("thomisidae")))
                .as("EOL overruled the model's Insecta, so nothing was written to insects").isEmpty();
    }

    private static UsernamePasswordAuthenticationToken naturalistWithVision() {
        NaturalistPrincipal principal = new NaturalistPrincipal(NaturalistName.of("patrick-way"), "Patrick",
                "gerald.durrell@naturalist.example", "{bcrypt}x", true, true, true);
        return new UsernamePasswordAuthenticationToken(principal, "n/a", principal.getAuthorities());
    }

    /** A small real JPEG, so the image store can decode, scale and tile it. */
    private static byte[] jpeg() throws IOException {
        BufferedImage image = new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }
}
