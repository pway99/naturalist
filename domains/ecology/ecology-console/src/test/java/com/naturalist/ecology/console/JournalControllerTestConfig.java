package com.naturalist.ecology.console;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.CatalogContribution.SearchableEntity;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.TestDirectories;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Spring Boot test composition for {@link JournalController} and {@link PhotoReviewController} slice tests ({@code @WebMvcTest}): the controller wired
 * from the in-memory ecology test context, no scan, no database, no Spring Security. The signed-in naturalist is
 * the {@code naturalist.currentNaturalistName} request attribute the app's header interceptor writes.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class JournalControllerTestConfig {

    /** The slice's one in-memory database, registered by the test class so it resets per test. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    static final Path IMAGE_ROOT = createImageRoot();
    static final FilesystemImageStore IMAGE_STORE = new FilesystemImageStore(IMAGE_ROOT, Resilience.noOp());

    static final EntityRef PIPEVINE_SWALLOWTAIL =
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));
    static final EntityRef HONEY_BEE = new EntityRef(new InsectsDomain(), InsectSpeciesName.of("apis-mellifera"));
    static final EntityRef BORAGE = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("borago-officinalis"));
    static final EntityRef CALIFORNIA_PIPEVINE =
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica"));
    /** The honey bee's genus and family, as its domain lists them as ancestors; the catalogue below holds neither. */
    static final EntityRef APIS = new EntityRef(new InsectsDomain(), InsectGenusName.of("apis"));
    static final EntityRef APIDAE = new EntityRef(new InsectsDomain(), InsectFamilyName.of("apidae"));
    /** A real plant the catalogue below does not hold. */
    static final EntityRef WHITE_CLOVER = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("trifolium-repens"));

    static final Catalog CATALOG = CatalogAssembly.from(List.of(
            contribution(new InsectsDomain(), PIPEVINE_SWALLOWTAIL, HONEY_BEE),
            contribution(new PlantsDomain(), CALIFORNIA_PIPEVINE, BORAGE)));

    static final EcologyTestContext ECOLOGY = EcologyTestContext.create(DATABASE, IMAGE_STORE, CATALOG);

    private static Path createImageRoot() {
        try {
            return TestDirectories.create("ecology-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static CatalogContribution contribution(DomainId domain, EntityRef... refs) {
        return new CatalogContribution() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Stream<SearchableEntity> searchableEntities() {
                return Stream.of(refs).map(ref -> new SearchableEntity(ref, Stream.of(ref.displayLabel())));
            }
        };
    }

    @Bean
    JournalController logController() {
        return new JournalController(ECOLOGY.journalQuery(), ECOLOGY.journalCommand(), ECOLOGY.conditionQuery(),
                ECOLOGY.patternQuery(), ECOLOGY.participantQuery(), IMAGE_STORE, ECOLOGY.participantRefCodec(),
                ECOLOGY.zoneQuery());
    }

    @Bean
    PhotoReviewController photoReviewController() {
        return new PhotoReviewController(ECOLOGY.photoReviewQuery(), ECOLOGY.photoReviewCommand(),
                ECOLOGY.photoQuery(), IMAGE_STORE);
    }

    @Bean
    JournalUploadAdvice uploadAdvice() {
        return new JournalUploadAdvice();
    }
}
