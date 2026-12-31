package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import com.naturalist.vertebrates.reptile.ReptileVenomTestEntitySource;
import com.naturalist.vertebrates.reptile.VenomStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What a reader sees on the birds and reptiles pages, over the seed data and a few records that are only tests. */
@WebMvcTest
class VertebratesPagesWebMvcTest {

    private static final String UNKNOWN = "We don't know yet if this is venomous. Don't touch it.";

    @RegisterExtension
    static final NaturalistTestExtension database = VertebratesControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void aRankWithAnEolPage_linksToTheFactsOnThatPage() throws Exception {
        assertThat(page("/vertebrates/sceloporus-occidentalis"))
                .contains("href=\"/eol/pages/790717\"")
                .doesNotContain("/eol/lookup");
    }

    // ── What must never go wrong ─────────────────────────────────────────

    @Test
    void aReptileWithNoVenomRecord_saysWeDoNotKnow() throws Exception {
        assertThat(page("/vertebrates/contia-tenuis"))
                .contains(UNKNOWN)
                .doesNotContain("Not venomous");
    }

    @Test
    void aHarmlessRecordOnTheFamily_doesNotReachASpeciesBelow() throws Exception {
        database.getNamed(ReptileVenomTestEntitySource.class).insert(new ReptileVenom(ReptileVenomId.create(),
                VertebrateFamilyName.of("colubridae"), VenomStatus.NOT_VENOMOUS, null));

        assertThat(page("/vertebrates/contia-tenuis"))
                .contains(UNKNOWN)
                .doesNotContain("Not venomous");
    }

    @Test
    void aRattlesnakeWithNoRecordOfItsOwn_showsTheDangerOfItsFamily() throws Exception {
        assertThat(page("/vertebrates/genera/crotalus"))
                .contains("safety-danger")
                .contains("VENOMOUS.")
                .contains("(true of the family Viperidae)");
    }

    @Test
    void theDangerNotice_comesBeforeEverythingElseAboutTheAnimal() throws Exception {
        String page = page("/vertebrates/crotalus-oreganus");

        assertThat(page.indexOf("safety-danger")).isPositive()
                .isLessThan(page.indexOf("vertebrate-facts"))
                .isLessThan(page.indexOf("description-tabs"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sceloporus-occidentalis", "elgaria-multicarinata", "plestiodon-skiltonianus",
            "pituophis-catenifer", "crotalus-oreganus", "contia-tenuis", "lampropeltis-californiae", "thamnophis-sirtalis",
            "trachemys-scripta", "actinemys-marmorata", "orders/squamata", "orders/testudines", "families/scincidae",
            "genera/thamnophis"})
    void everyReptilePage_saysNotToTouch_andHasNoNest(String reptile) throws Exception {
        assertThat(page("/vertebrates/" + reptile))
                .contains("safety-notice")
                .containsPattern("(Don't|don't|Never) touch it")
                .doesNotContain("<dt>Nest</dt>")
                .doesNotContain("<dt>Chicks</dt>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"calypte-anna", "aphelocoma-californica", "turdus-migratorius", "haemorhous-mexicanus",
            "zenaida-macroura", "mimus-polyglottos", "sayornis-nigricans", "dryobates-nuttallii", "melanerpes-formicivorus",
            "nucifraga-columbiana", "bubo-virginianus", "buteo-jamaicensis", "cathartes-aura", "charadrius-vociferus",
            "meleagris-gallopavo", "anas-platyrhynchos"})
    void everyBirdPage_showsItsNest_andNoReptileLines(String bird) throws Exception {
        assertThat(page("/vertebrates/" + bird))
                .contains("<dt>Nest</dt>")
                .doesNotContain("safety-notice")
                .doesNotContain("<dt>Young</dt>");
    }

    @Test
    void aBirdOrderWithNoEolPage_showsItsOtherSource_andNoEolLink() throws Exception {
        VertebrateOrderTestEntitySource orders = database.getNamed(VertebrateOrderTestEntitySource.class);
        orders.update(orders.getByName(VertebrateOrderName.of("passeriformes")).orElseThrow().withEolPage(null));

        assertThat(page("/vertebrates/orders/passeriformes"))
                .contains("<h2>Sources</h2>")
                .contains("naturalist-citation")
                .doesNotContain("eol-facts-link")
                .doesNotContain("href=\"\"");
    }

    @Test
    void aSquamateFamilyNobodyHasPlaced_isNotCalledALizard() throws Exception {
        database.getNamed(VertebrateFamilyTestEntitySource.class).insert(new VertebrateFamily(
                VertebrateFamilyName.of("testidae"), VertebrateOrderName.of("squamata"), TaxonomicFamily.of("Testidae"),
                new Description("a", "b", "c", "d"), Set.of(), null, null));

        assertThat(page("/reptiles")).containsSubsequence(
                ">Lizards</a>", "Western fence lizard",
                ">Snakes</a>", "Northern Pacific rattlesnake",
                ">Snakes and lizards, not sorted yet</a>", "Testidae",
                ">Turtles and tortoises</a>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/vertebrates/no-such-bird", "/vertebrates/Not_A_Slug", "/vertebrates/orders/nope",
            "/vertebrates/families/No Such", "/vertebrates/genera/nope", "/vertebrates/clades/nope"})
    void aNameWeDoNotHold_andOneThatIsNoName_areNotFound(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isNotFound());
    }

    // ── Lists ────────────────────────────────────────────────────────────

    @Test
    void eachGroupListsOnlyItsOwn() throws Exception {
        assertThat(page("/birds")).contains("California scrub-jay", "/vertebrates/turdus-migratorius")
                .doesNotContain("/vertebrates/crotalus-oreganus");
        assertThat(page("/reptiles")).contains("/vertebrates/crotalus-oreganus", "Pond slider")
                .doesNotContain("/vertebrates/turdus-migratorius");
    }

    @ParameterizedTest
    @CsvSource({"/vertebrates, /birds", "/vertebrates/orders, /vertebrates/orders/testudines",
            "/vertebrates/families, /vertebrates/families/emydidae", "/vertebrates/genera, /vertebrates/genera/actinemys"})
    void everyListOpens_withItsRanks(String list, String link) throws Exception {
        assertThat(page(list)).contains("href=\"" + link + "\"");
    }

    @Test
    void aNegativePage_isTheFirst() throws Exception {
        assertThat(page("/vertebrates/orders?page=-1")).contains("Squamata");
    }

    // ── Rank and clade pages ─────────────────────────────────────────────

    @Test
    void aBirdPage_saysWhereItSitsAndWhatWeKnow() throws Exception {
        assertThat(page("/vertebrates/aphelocoma-californica")).contains("<em>Aphelocoma californica</em>")
                .containsSubsequence("data-context-row=\"clades\"", "Reptilia", "Dinosauria", "Aves",
                        "data-context-row=\"ranks\"", "href=\"/birds\">Birds", "Passeriformes", "Corvidae", "Aphelocoma",
                        "<dt>Eats</dt>", "<dt>Active</dt>", "by day", "<dt>Nest</dt>", "a cup", "<dt>Chicks</dt>",
                        "helpless when they hatch", "<h2>Sources</h2>");
    }

    @Test
    void avesAnswersTheQuestion_andReptiliaLinksToBothLists() throws Exception {
        assertThat(page("/vertebrates/clades/aves")).contains("Is a bird a reptile?", "On the tree of life, yes.",
                "/vertebrates/orders/passeriformes");
        assertThat(page("/vertebrates/clades/reptilia")).contains("href=\"/reptiles\"", "href=\"/birds\"",
                "/vertebrates/orders/squamata").doesNotContain("Families placed in this clade");
        assertThat(page("/vertebrates/clades/serpentes")).contains("Families placed in this clade",
                "/vertebrates/families/viperidae").doesNotContain("/vertebrates/families/scincidae");
    }

    @Test
    void aCladeThatIsNotOurs_goesToItsOwnConsole() throws Exception {
        mockMvc.perform(get("/vertebrates/clades/arachnida"))
                .andExpect(redirectedUrl("/arachnids/clades/arachnida"));
        mockMvc.perform(get("/vertebrates/clades/animalia"))
                .andExpect(redirectedUrl("/insects/clades/animalia"));
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }
}
