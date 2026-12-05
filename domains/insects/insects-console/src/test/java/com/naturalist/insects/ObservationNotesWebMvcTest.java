package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.test.ImageFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The notes limit belongs to {@link OrganismObservation}. Each form's endpoint (photo, sighting, notes
 * edit, identify) stops an over-long note itself: it counts the refusal under its own name and answers
 * {@code ?error=notes} without calling the command, so the command's own notes check never counts it and
 * nothing is written. The photo endpoints check a claimed area the same way, before the image bytes are
 * read: {@code ?error=area}, counted once at the edge, the upload never read and the command never called.
 */
@WebMvcTest
class ObservationNotesWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final NaturalistName ME = NaturalistName.of("pat-way");

    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("battus-philenor");

    private static final String TOO_LONG = "a".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1);

    @Autowired
    MockMvc mockMvc;

    @Test
    void addImage_notesOverMaxLength_redirectsWithNotesError_andStoresNothing() throws Exception {
        Set<Path> filesBefore = storedFiles();
        int observationsBefore = observationsOfSpecies();

        mockMvc.perform(multipart("/insects/battus-philenor/images")
                .file(photo())
                .param("notes", TOO_LONG)
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=notes"));

        assertThat(database.counts().violations("InsectsController.addImage.notes")).as("edge count").hasSize(1);
        assertThat(database.counts().violations("InsectPhotoCommandImpl.add.notes")).as("the command was never called").isEmpty();
        assertThat(storedFiles()).isEqualTo(filesBefore);
        assertThat(observationsOfSpecies()).isEqualTo(observationsBefore);
    }

    @Test
    void addImage_notesAtMaxLength_isAdded() throws Exception {
        int observationsBefore = observationsOfSpecies();

        mockMvc.perform(multipart("/insects/battus-philenor/images")
                .file(photo())
                .param("notes", "a".repeat(OrganismObservation.MAX_NOTES_LENGTH))
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor"));

        assertThat(observationsOfSpecies()).isEqualTo(observationsBefore + 1);
    }

    @Test
    void detail_rendersNotesError() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor?error=notes").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Notes can be at most 2000 characters; nothing was saved.")));
    }

    @Test
    void observe_notesOverMaxLength_redirectsWithNotesError_andRecordsNothing() throws Exception {
        int observationsBefore = observationsOfSpecies();

        mockMvc.perform(post("/insects/battus-philenor/observe")
                .param("notes", TOO_LONG)
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=notes"));

        assertThat(database.counts().violations("InsectsController.observe.notes")).as("edge count").hasSize(1);
        assertThat(database.counts().violations("InsectSightingCommandImpl.record.notes"))
                .as("the command was never called").isEmpty();
        assertThat(observationsOfSpecies()).isEqualTo(observationsBefore);
    }

    @Test
    void updateNotes_notesOverMaxLength_redirectsWithNotesError_andLeavesNotesUnchanged() throws Exception {
        InsectObservationId id = InsectsControllerTestConfig.INSECTS.insectCommand().sightings().record(SPECIES, ME, "old");

        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", TOO_LONG)
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=notes"));

        assertThat(database.counts().violations("InsectsController.updateNotes.notes")).as("edge count").hasSize(1);
        assertThat(database.counts().violations("InsectSightingCommandImpl.updateNotes.notes"))
                .as("the command was never called").isEmpty();
        assertThat(InsectsControllerTestConfig.INSECTS.insectQuery().observations().getByName(id)
                .orElseThrow().notes()).isEqualTo("old");
    }

    @Test
    void updateNotes_fromFamilyPage_redirectsBackWithNotesError_andThePageRenders() throws Exception {
        InsectObservationId id = InsectsControllerTestConfig.INSECTS.insectCommand().sightings().record(SPECIES, ME, "old");

        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", TOO_LONG)
                .param("returnPath", "/insects/families/papilionidae")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/families/papilionidae?error=notes"));

        mockMvc.perform(get("/insects/families/papilionidae?error=notes").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk());
    }

    @Test
    void identify_notesOverMaxLength_redirectsWithNotesError_andStoresNothing() throws Exception {
        Set<Path> filesBefore = storedFiles();

        mockMvc.perform(multipart("/insects/identify")
                .file(photo())
                .param("notes", TOO_LONG)
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/identify?error=notes"));

        assertThat(database.counts().violations("InsectsController.identify.notes")).as("edge count").hasSize(1);
        assertThat(database.counts().violations("InsectIdentificationCommandImpl.identify.notes"))
                .as("the command was never called").isEmpty();
        assertThat(storedFiles()).isEqualTo(filesBefore);
    }

    @Test
    void addImage_areaOffTheLattice_redirectsWithAreaError_beforeReadingTheImage() throws Exception {
        Set<Path> filesBefore = storedFiles();
        int observationsBefore = observationsOfSpecies();
        ObservationNotesWebMvcTest.CountingPhoto upload = new CountingPhoto();

        mockMvc.perform(multipart("/insects/battus-philenor/images")
                .file(upload)
                .param("areaLat", "not-a-cell")
                .param("areaLon", "0")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=area"));

        assertAreaStoppedAtEdge("addImage", "InsectPhotoCommandImpl.add", upload);
        assertThat(storedFiles()).isEqualTo(filesBefore);
        assertThat(observationsOfSpecies()).isEqualTo(observationsBefore);
    }

    @Test
    void identify_areaOffTheLattice_redirectsWithAreaError_beforeReadingTheImage() throws Exception {
        Set<Path> filesBefore = storedFiles();
        ObservationNotesWebMvcTest.CountingPhoto upload = new CountingPhoto();

        mockMvc.perform(multipart("/insects/identify")
                .file(upload)
                .param("areaLat", "not-a-cell")
                .param("areaLon", "0")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/identify?error=area"));

        assertAreaStoppedAtEdge("identify", "InsectIdentificationCommandImpl.identify", upload);
        assertThat(storedFiles()).isEqualTo(filesBefore);
    }

    /** The endpoint counted the area refusal once, never read the upload, and the command never checked anything. */
    private void assertAreaStoppedAtEdge(String endpoint, String command, CountingPhoto upload) {
        assertThat(database.counts().violationsUnder("InsectsController." + endpoint + ".area")).as("edge count").hasSize(1);
        assertThat(upload.bytesRead.get()).as("the image bytes were never read").isZero();
        assertThat(database.counts().all())
                .filteredOn(r -> r.name().startsWith(command + "."))
                .as("the command was never called")
                .isEmpty();
    }

    /** A photo that counts how often its bytes are read. */
    private static final class CountingPhoto extends MockMultipartFile {
        final AtomicInteger bytesRead = new AtomicInteger();

        CountingPhoto() {
            super("image", "photo.jpg", "image/jpeg", ImageFixtures.decodableJpeg());
        }

        @Override
        public byte[] getBytes() throws IOException {
            bytesRead.incrementAndGet();
            return super.getBytes();
        }
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("image", "photo.jpg", "image/jpeg", ImageFixtures.decodableJpeg());
    }

    private static int observationsOfSpecies() {
        return (int) InsectsControllerTestConfig.INSECTS.insectQuery().observations().forNaturalist(ME).stream()
                .filter(o -> o.subject().equals(SPECIES))
                .count();
    }

    /** Every regular file in the store, photos and tiles alike, so a leaked tile is seen. */
    private static Set<Path> storedFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(InsectsControllerTestConfig.IMAGE_ROOT)) {
            return walk.filter(Files::isRegularFile).collect(Collectors.toCollection(java.util.HashSet::new));
        }
    }
}
