package com.naturalist.identification.console;

import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.journal.EcologyRecordingJournalCommand;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.identification.IdentificationTestContext;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.stream.Stream;

/**
 * Spring Boot test composition for {@link IdentificationController} and {@link RankPhotoController} slice tests
 * ({@code @WebMvcTest}): the first over the real journal of the ecology test context, the second over the real rank
 * photo command and query of the identification test context, rendered through the shared
 * {@link ConsoleSliceRenderConfiguration}. No model is asked: the worker that would ask it is not part of the journal's
 * commands, and recording what it answers is covered in ecology-core.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class IdentificationControllerTestConfig {

    /** The slice's one in-memory database and its Observer counts; registered by the slice test, so it resets per test. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /** The one image store the page and the journal share, as in the app; recovered before each test. */
    static final ImageStoreMock IMAGE_STORE = new ImageStoreMock();

    static final EntityRef CALIFORNIA_PIPEVINE =
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica"));
    static final EntityRef SUNFLOWER = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("helianthus-annuus"));
    static final EntityRef PIPEVINE_SWALLOWTAIL =
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));

    /** The real journal, over the catalogue the organism search reads. The identify page names no participant. */
    static final EcologyTestContext ECOLOGY = EcologyTestContext.create(DATABASE, IMAGE_STORE,
            CatalogAssembly.from(List.of(
                    contribution(new PlantsDomain(), CALIFORNIA_PIPEVINE, SUNFLOWER),
                    contribution(new InsectsDomain(), PIPEVINE_SWALLOWTAIL))));

    /** Moving a rank photo, over stand-ins for the organism domains; emptied before each test. */
    static final IdentificationTestContext IDENTIFICATION = IdentificationTestContext.create(DATABASE, IMAGE_STORE);

    /** The address of an organism's page, as the app's linkers would give it. */
    static final EntityRefLinker LINKER = ref -> "/" + ref.domain().value() + "/" + ref.displayLabel();

    /** The journal's commands as the page reaches them: the identify page submits, and runs no other. */
    static final EcologyRecordingJournalCommand JOURNAL =
            ECOLOGY.recordingJournalCommand("sightings.recordIdentified");

    private static CatalogContribution contribution(DomainId domain, EntityRef... refs) {
        return new CatalogContribution() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Stream<SearchEntry> searchEntries() {
                return Stream.of(refs).map(ref -> new SearchEntry(ref, Stream.of(ref.displayLabel())));
            }
        };
    }

    @Bean
    IdentificationController identificationController() {
        return new IdentificationController(JOURNAL, IMAGE_STORE);
    }

    @Bean
    RankPhotoController rankPhotoController() {
        return new RankPhotoController(IDENTIFICATION.rankPhotoCommand(), IDENTIFICATION.rankPhotoQuery(),
                ECOLOGY.participantQuery(), ECOLOGY.participantRefCodec(), LINKER);
    }
}
