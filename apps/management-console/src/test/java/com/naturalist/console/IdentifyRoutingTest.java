package com.naturalist.console;

import com.naturalist.arachnids.ArachnidQuery;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.plants.PlantQuery;
import com.naturalist.plants.PlantSpeciesName;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code /identify} records into the journal, end to end through the app: the shared identify page, the journal, the
 * pipeline (name only), EOL's seed slice and the receiver of the right domain, then the naturalist's private sighting
 * of the identified organism with the photo tagged. A spider photo the model calls an insect lands as an arachnid
 * participant (EOL places Misumena vatia under Araneae in Arachnida, overruling the model's Insecta), and the sighting
 * page shows the routing note once; a honey bee lands as an insect participant and a coast live oak, behind the
 * geranium bed, as a plant participant, EOL placing it under Archaeplastida. No photo reaches a public rank page. Only
 * the model is faked, answering by the target words; the catalogue is the in-memory mock data, never the standing
 * database.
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

    /**
     * A coast live oak, the EOL seed slice's plant (Fagales, Fagaceae, Quercus under Archaeplastida), which the plants
     * catalogue does not hold yet; the plant block carries the new species' growth habit and life cycle, so no
     * follow-up turn is needed.
     */
    private static final String COAST_LIVE_OAK = """
            {
              "outcome": "IDENTIFIED",
              "revealsAddress": false,
              "addressSeen": null,
              "kingdom": "Plantae",
              "class": "Magnoliopsida",
              "order": "Fagales",
              "family": "Fagaceae",
              "genus": "Quercus",
              "species": "Quercus agrifolia",
              "identifiedRank": "SPECIES",
              "commonName": "Coast live oak",
              "descriptionPreschool": "A big oak tree with spiky green leaves all year.",
              "descriptionElementary": "An evergreen oak whose cupped, holly-like leaves stay green in winter.",
              "descriptionSecondary": "An evergreen red oak of the California coast with convex, spine-toothed leaves.",
              "descriptionUniversity": "A sclerophyllous evergreen oak of section Lobatae, native to coastal California.",
              "features": ["convex spine-toothed leaves"],
              "confidence": 0.9,
              "evidence": "Cupped, spine-toothed evergreen leaves and slender acorns",
              "routingNote": null,
              "plant": {"growthHabit": "TREE", "lifeCycle": "PERENNIAL"}
            }
            """;

    /** A honey bee, already in the insects catalogue, under Insecta in the EOL seed slice. */
    private static final String HONEY_BEE = """
            {
              "outcome": "IDENTIFIED",
              "revealsAddress": false,
              "addressSeen": null,
              "kingdom": "Animalia",
              "class": "Insecta",
              "order": "Hymenoptera",
              "family": "Apidae",
              "genus": "Apis",
              "species": "Apis mellifera",
              "identifiedRank": "SPECIES",
              "commonName": "Western honey bee",
              "descriptionPreschool": "A fuzzy striped bee that makes honey.",
              "descriptionElementary": "A bee that lives in big colonies and visits flowers for nectar and pollen.",
              "descriptionSecondary": "A eusocial bee kept worldwide for honey and pollination.",
              "descriptionUniversity": "An apid bee of the tribe Apini, a managed generalist pollinator.",
              "features": [],
              "confidence": 0.9,
              "evidence": "Amber banded abdomen and pollen baskets on the hind legs",
              "routingNote": null,
              "insect": {"guilds": ["POLLINATOR"], "beneficial": true}
            }
            """;

    /** The target words of the plant test, which the fake model answers with the oak. */
    private static final String GERANIUM_TARGET = "the oak behind the geranium bed";

    /** The target words of the insect test, which the fake model answers with the honey bee. */
    private static final String BEE_TARGET = "the bee on the lavender";

    private static final NaturalistName NATURALIST = NaturalistName.of("patrick-way");

    @TestConfiguration
    static class ScriptedVision {
        @Bean
        @Primary
        VisionService byTarget() {
            return (Image image, ToolSchema tool, String systemPrompt) -> new VisionExchange() {
                @Override
                public ToolResult result() {
                    return new ToolResult(tool.name(), systemPrompt.contains(GERANIUM_TARGET) ? COAST_LIVE_OAK
                            : systemPrompt.contains(BEE_TARGET) ? HONEY_BEE : SPIDER_CALLED_INSECT);
                }

                @Override
                public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
                    throw new AssertionError("neither identification takes a follow-up turn");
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

    @Autowired
    PlantQuery plantQuery;

    @Autowired
    JournalQuery journalQuery;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void identify_spiderPhoto_landsAsAnArachnidParticipant() throws Exception {
        MvcResult landed = identify("spider.jpg", "the white spider on the goldenrod", "203.0.113.11");

        assertLandsAsTheOnlyParticipant(landed, "arachnids", "misumena-vatia");
        mockMvc.perform(get(landed.getResponse().getRedirectedUrl()).flashAttrs(landed.getFlashMap())
                        .with(authentication(naturalistWithVision())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("From the identifier (model-written):")))
                .andExpect(content().string(containsString("Spiders are arachnids, not insects")));

        assertThat(arachnidQuery.images().forParentName(ArachnidSpeciesName.of("misumena-vatia")).stream().toList())
                .as("the photo stays in the journal: nothing reaches the public species page").isEmpty();
        assertThat(insectQuery.families().getByName(InsectFamilyName.of("thomisidae")))
                .as("EOL overruled the model's Insecta, so nothing was written to insects").isEmpty();
    }

    @Test
    void identify_beePhoto_landsAsAnInsectParticipant() throws Exception {
        long publicPhotos = insectQuery.images().forParentName(InsectSpeciesName.of("apis-mellifera")).stream()
                .count();

        MvcResult landed = identify("bee.jpg", BEE_TARGET, "203.0.113.12");

        assertLandsAsTheOnlyParticipant(landed, "insects", "apis-mellifera");
        assertThat(landed.getFlashMap().isEmpty()).as("the model wrote no routing note, so no banner").isTrue();
        assertThat(insectQuery.images().forParentName(InsectSpeciesName.of("apis-mellifera")).stream().count())
                .as("the photo stays in the journal: nothing reaches the public species page")
                .isEqualTo(publicPhotos);
    }

    @Test
    void identify_geraniumTarget_landsAsAPlantParticipant() throws Exception {
        MvcResult landed = identify("oak.jpg", GERANIUM_TARGET, "203.0.113.13");

        assertLandsAsTheOnlyParticipant(landed, "plants", "quercus-agrifolia");
        assertThat(landed.getFlashMap().isEmpty())
                .as("the model wrote no routing note, so no banner").isTrue();
        mockMvc.perform(get("/plants/quercus-agrifolia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("quercus-agrifolia")))
                .andExpect(content().string(not(containsString("/plants/images/"))));

        assertThat(plantQuery.images().forParentName(PlantSpeciesName.of("quercus-agrifolia")).stream().toList())
                .as("the photo stays in the journal: nothing reaches the public species page").isEmpty();
    }

    /**
     * Posts the photo from its own client address, so the app's per-client identify ceiling (two a minute) never
     * refuses one of these tests for the others' posts.
     */
    private MvcResult identify(String fileName, String target, String client) throws Exception {
        MockMultipartFile photo = new MockMultipartFile("image", fileName, "image/jpeg", jpeg());
        return mockMvc.perform(multipart("/identify").file(photo)
                        .param("target", target)
                        .with(request -> {
                            request.setRemoteAddr(client);
                            return request;
                        })
                        .with(csrf())
                        .with(authentication(naturalistWithVision())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/journal/sightings/*"))
                .andReturn();
    }

    /** The sighting the naturalist landed on holds the identified organism alone, and its photo shows it. */
    private void assertLandsAsTheOnlyParticipant(MvcResult landed, String domain, String name) {
        String url = landed.getResponse().getRedirectedUrl();
        SightingId id = SightingId.of(UUID.fromString(url.substring("/journal/sightings/".length())));
        Sighting sighting = journalQuery.sightings().forNaturalistAndId(NATURALIST, id).orElseThrow();
        assertThat(sighting.participants()).singleElement().satisfies(participant -> {
            assertThat(participant.subject().domain().value()).isEqualTo(domain);
            assertThat(NamedValues.value(participant.subject().name())).isEqualTo(name);
        });
        assertThat(sighting.identification()).as("the sighting carries the model's identification").isNotNull();
        EntityRef identified = sighting.participants().getFirst().subject();
        List<SightingPhoto> photos = journalQuery.photos().forSightings(Set.of(id)).stream().toList();
        assertThat(photos).as("the photo is kept privately, tagged with the identified organism").singleElement()
                .satisfies(photo -> assertThat(photo.shows()).containsExactly(identified));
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
