package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code GET /api/v1/insects/species/{slug}}: the card, for an anonymous and a signed-in viewer, and its 404s. */
@SpringBootTest(classes = InsectsRestApiTestApplication.class)
class InsectSpeciesRestControllerTest {

    private static final NaturalistName FLORA = NaturalistName.of("flora-mendez");

    @RegisterExtension
    static NaturalistTestExtension nte = InsectsRestApiTestApplication.DATABASE;

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void species_anonymous_answersTheCard() throws Exception {
        mockMvc.perform(get("/api/v1/insects/species/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.id").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.scientificName").value("Battus philenor"))
                .andExpect(jsonPath("$.trees.ranks[-1:].rank").value(hasItem("Species")))
                .andExpect(jsonPath("$.guilds[0]").value("Keystone"))
                .andExpect(jsonPath("$.description.preschool").isString())
                .andExpect(jsonPath("$.stages[3].kind").value("adult"))
                .andExpect(jsonPath("$.broods.pattern").value("Indeterminate"))
                .andExpect(jsonPath("$.photos[0].photo").isString())
                .andExpect(jsonPath("$.photos[0].yours").value(false))
                .andExpect(jsonPath("$.viewer.signedIn").value(false))
                .andExpect(jsonPath("$.viewer.collected").value(nullValue()));
    }

    @Test
    void species_signedInViewerWithAPhoto_seesItMarked() throws Exception {
        InsectsTestContext insects = InsectsRestApiTestApplication.INSECTS;
        InsectSpeciesName battus = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;
        InsectObservationId observation = InsectObservationId.create();
        insects.insectCommand().observations().insert(new OrganismObservation<>(observation, FLORA, battus,
                Instant.now(), null, null, null, null));
        PhotoId photo = PhotoId.create();
        insects.insectCommand().images().insert(new OrganismImage<>(InsectImageId.create(), battus, Instant.now(), photo,
                observation));

        mockMvc.perform(get("/api/v1/insects/species/battus-philenor")
                .requestAttr(InsectSpeciesRestController.CURRENT_NATURALIST_ATTRIBUTE, NamedValues.value(FLORA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos[0].photo").value(NamedValues.value(photo).toString()))
                .andExpect(jsonPath("$.photos[0].yours").value(true))
                .andExpect(jsonPath("$.viewer.signedIn").value(true))
                .andExpect(jsonPath("$.viewer.collected").value(true));
    }

    @Test
    void species_unknownSlug_isANotFoundProblem() throws Exception {
        mockMvc.perform(get("/api/v1/insects/species/no-such-insect"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("No insect species has that name."));
    }

    @Test
    void species_malformedSlug_isANotFoundProblem() throws Exception {
        mockMvc.perform(get("/api/v1/insects/species/Not_A_Slug"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void species_aGenusSlug_isANotFoundProblem() throws Exception {
        mockMvc.perform(get("/api/v1/insects/species/battus"))
                .andExpect(status().isNotFound());
    }
}
