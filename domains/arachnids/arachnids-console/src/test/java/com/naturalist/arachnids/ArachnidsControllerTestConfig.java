package com.naturalist.arachnids;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.ValueObject;
import com.naturalist.events.DomainEvents;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.context.TestGraph;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Spring Boot test composition for {@link ArachnidsController} slice tests ({@code @WebMvcTest}): the
 * controller wired from the in-memory arachnids graph and the library's clade read model, rendered through
 * the shared {@link ConsoleSliceRenderConfiguration}.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class ArachnidsControllerTestConfig {

    /** The slice's single in-memory database, registered by the slice test and wired into the beans below. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /** The journal the rank pages read the signed-in naturalist's own sightings from: a test puts them here. */
    static final ArachnidsJournalQueryFake JOURNAL = new ArachnidsJournalQueryFake();

    /** The events the Redescribe button published: the slice's {@link DomainEvents} records them, delivering nothing. */
    static final List<ValueObject> PUBLISHED = new CopyOnWriteArrayList<ValueObject>();

    private static final DomainEvents EVENTS = new DomainEvents() {
        @Override
        public <E extends ValueObject> void publish(E event) {
            PUBLISHED.add(event);
        }

        @Override
        public <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler) {
        }
    };

    @Bean
    ArachnidsController arachnidsController() {
        TestGraph arachnids = TestGraph.create(DATABASE);
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        CladesTestContext clades = CladesTestContext.create(DATABASE);
        return new ArachnidsController(
                arachnids.get(ArachnidQuery.class),
                clades.treeOfLifeQuery(),
                JOURNAL);
    }

    @Bean
    ArachnidRedescribeController arachnidRedescribeController() {
        return new ArachnidRedescribeController(TestGraph.create(DATABASE).get(ArachnidQuery.class), EVENTS);
    }
}
