package com.naturalist.insects;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.EcologyRecordingJournalQuery;
import com.naturalist.ecology.journal.EcologySightingTestEntitySource;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The species listing filters to the signed-in naturalist's observed species when
 * the collection lens is on, and shows the full catalog otherwise. A DB-free,
 * scan-free, security-free {@code @WebMvcTest} slice ({@link InsectsControllerTestConfig});
 * the current naturalist is the {@code naturalist.currentNaturalistName} request
 * attribute. With the lens on, a species also counts when it takes part in a sighting in the naturalist's own
 * journal, so a test of observations alone signs in as {@code field-observer}, whose journal is empty
 * ({@code patrick-way}'s, in the shared data, holds both battus-philenor and apis-mellifera).
 */
@WebMvcTest
class MyCollectionWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final EcologyRecordingJournalQuery RECORDED_JOURNAL = InsectsControllerTestConfig.RECORDED_JOURNAL;

    @Autowired
    MockMvc mockMvc;

    @BeforeEach
    void forgetTheJournal() {
        RECORDED_JOURNAL.forget();
    }

    @Test
    void lens_journalSightingOnly_countsAsCollected() throws Exception {
        // journal-keeper has no insect observation, only a journal sighting of apis-mellifera
        inJournal(sighting("journal-keeper", "apis-mellifera"));

        mockMvc.perform(get("/insects/species")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "journal-keeper"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/insects/apis-mellifera/life-stages\"")))
                .andExpect(content().string(not(containsString("battus-philenor"))))
                .andExpect(content().string(not(containsString("No insects in your collection yet"))));
        assertThat(RECORDED_JOURNAL.reads()).as("one journal read for the list page").hasSize(1);
        mockMvc.perform(get("/insects/apis-mellifera")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "journal-keeper"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In your collection")))
                .andExpect(content().string(not(containsString("start your collection"))))
                .andExpect(content().string(containsString(
                        "No photos of yours here yet — share one from your journal.")));
    }

    @Test
    void lens_observationOnly_stillCounts() throws Exception {
        InsectsControllerTestConfig.observed(InsectSpeciesName.of("battus-philenor"), NaturalistName.of("field-observer"), null);
        mockMvc.perform(get("/insects/species")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "field-observer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/insects/battus-philenor/life-stages\"")));
        mockMvc.perform(get("/insects/battus-philenor")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "field-observer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In your collection")));
    }

    @Test
    void lens_otherNaturalistsJournal_notCounted() throws Exception {
        inJournal(sighting("someone-else", "apis-mellifera"));

        mockMvc.perform(get("/insects/species")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "empty-collector"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("apis-mellifera"))))
                .andExpect(content().string(containsString("No insects in your collection yet")));
        mockMvc.perform(get("/insects/apis-mellifera")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "empty-collector"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("In your collection"))))
                .andExpect(content().string(containsString(
                        "No photos of yours here yet — record a sighting in your journal to start your collection.")));
    }

    @Test
    void lensOff_readsNoJournalForTheList() throws Exception {
        inJournal(sighting("journal-keeper", "apis-mellifera"));

        mockMvc.perform(get("/insects/species").requestAttr(CURRENT_NATURALIST, "journal-keeper"))
                .andExpect(status().isOk());
        assertThat(RECORDED_JOURNAL.reads()).isEmpty();
    }

    @Test
    void lensOn_filtersToObservedSpecies() throws Exception {
        InsectsControllerTestConfig.observed(InsectSpeciesName.of("battus-philenor"), NaturalistName.of("field-observer"), null);
        mockMvc.perform(get("/insects/species")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "field-observer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("battus-philenor")))
                .andExpect(content().string(not(containsString("apis-mellifera"))));
    }

    @Test
    void lensOff_showsFullCatalog() throws Exception {
        mockMvc.perform(get("/insects/species").requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("apis-mellifera")));
    }

    @Test
    void mineParam_isIgnored_afterRetirement() throws Exception {
        // ?mine=true must no longer filter -- only the session lens does.
        mockMvc.perform(get("/insects/species").param("mine", "true")
                .requestAttr(CURRENT_NATURALIST, "patrick-way"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("apis-mellifera")));
    }

    @Test
    void emptyCollection_showsNudge() throws Exception {
        // A naturalist with no seeded observations, lens on -> the empty-collection nudge.
        mockMvc.perform(get("/insects/species")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "empty-collector"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "No insects in your collection yet — record a sighting in your journal to start it.")));
    }

    @Test
    void mine_withManyCollectedSpecies_pagesInsteadOfEmptying() throws Exception {
        // More collected species than one console page: the lens pages over the naturalist's
        // collection, so page 1 holds the overflow instead of an empty filter over catalogue page 1.
        InsectsTestContext insects = InsectsControllerTestConfig.INSECTS;
        InsectSpeciesInfo template = insects.insectQuery().species()
                .findPage(PageRequest.first(1)).content().getFirst();
        // Enough species for three catalogue pages.
        for (int i = 0; i < 2 * PageRequest.DEFAULT_CONSOLE_PAGE_SIZE; i++) {
            insects.insectCommand().species().insert(new InsectSpeciesInfo(
                    // the name is the genus and epithet slugged (nameIsGenusAndEpithet)
                    InsectSpeciesName.of(NamedValues.value(template.genusName()) + "-zzextra" + i), template.genusName(),
                    TaxonomicSpecies.of("zzextra" + i),
                    template.description(), template.commonNames(), null, null, null, null, null,
                    null, null, null, null, null));
        }
        // Collect every species except those on catalogue page 1 -- still more than one page --
        // so a lens that merely filters catalogue page 1 renders it empty.
        java.util.Set<InsectSpeciesName> catalogPageOne = insects.insectQuery().species()
                .findPage(PageRequest.console(1)).content().stream()
                .map(InsectSpeciesInfo::name).collect(java.util.stream.Collectors.toSet());
        List<InsectSpeciesInfo> collected = Pages.stream(PageRequest.MAX_PAGE_SIZE,
                insects.insectQuery().species()::findPage)
                .filter(species -> !catalogPageOne.contains(species.name())).toList();
        assertThat(collected).hasSizeGreaterThan(PageRequest.DEFAULT_CONSOLE_PAGE_SIZE);
        // Seeded through the observation port, one insert per sighting.
        NaturalistName collector = NaturalistName.of("page-collector");
        for (InsectSpeciesInfo species : collected) {
            InsectsControllerTestConfig.observed(species.name(), collector, null);
        }

        String body = mockMvc.perform(get("/insects/species").param("page", "1")
                .sessionAttr("insects.collectionLens", true)
                .requestAttr(CURRENT_NATURALIST, "page-collector"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/life-stages\"")))
                .andExpect(content().string(not(containsString("No insects in your collection yet"))))
                .andReturn().getResponse().getContentAsString();
        // The page holds the viewer's collection, and none of catalogue page 1 -- which a dropped
        // lens would render for page=1.
        assertThat(collected).anySatisfy(species ->
                assertThat(body).contains("/insects/" + NamedValues.value(species.name()) + "/life-stages\""));
        assertThat(catalogPageOne).allSatisfy(name ->
                assertThat(body).doesNotContain("/insects/" + NamedValues.value(name) + "/life-stages\""));
    }

    private static Sighting sighting(String observedBy, String species) {
        EntityRef subject = new EntityRef(new InsectsDomain(), InsectSpeciesName.of(species));
        return new Sighting(SightingId.create(), NaturalistName.of(observedBy), List.of(new Participant(subject, null, null)),
                List.of(), Instant.parse("2026-12-14T17:00:00Z"), null, null, null, null, null);
    }

    /** Puts {@code sighting} in the journal's in-memory table, which the database extension resets per test. */
    private static void inJournal(Sighting sighting) {
        database.getNamed(EcologySightingTestEntitySource.class).insert(sighting);
    }
}
