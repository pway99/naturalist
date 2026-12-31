package com.naturalist.restapi;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityKind;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRelations;
import com.naturalist.catalog.AppRefLinker;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.LinkKind;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.catalog.SightingLinker;
import com.naturalist.clues.ClueQuery;
import com.naturalist.clues.Clues;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.infrastructure.RestApi;
import com.naturalist.insects.InsectViewQuery;
import com.naturalist.insects.InsectsTestContext;
import com.naturalist.photos.PhotoId;
import com.naturalist.resilience.Resilience;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The module's own beans and every domain rest-api's {@link RestApi} controllers, composed as the app composes them.
 * The graph runs over a small graph of its own: the pipevine swallowtail, the
 * pipevine its larva eats (catalogued), the buckeye its adult drinks from (not catalogued yet), and the starthistle a
 * link its family owns reaches (inherited by the species, and not catalogued either). No console is on this classpath; the domains' queries come from their test contexts.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ComponentScan(basePackages = {"com.naturalist.restapi", "com.naturalist.catalog"})
@ComponentScan(basePackages = {"com.naturalist.insects", "com.naturalist.clues"}, useDefaultFilters = false,
        includeFilters = @ComponentScan.Filter(RestApi.class))
public class ApiTestApplication {

    /** The insects routes read the real insects queries, from the in-memory test context. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    @Bean
    InsectViewQuery insectViewQuery() {
        return InsectsTestContext.create(DATABASE).insectViewQuery();
    }

    /** No entry has clues here: the route's own tests, in clues-rest-api, read real ones. */
    @Bean
    ClueQuery clueQuery() {
        return focus -> new Clues(focus, List.of(), true);
    }

    record Domain(String value, @Nullable EntityKind naturalKind) implements DomainId {
    }

    static final class Slug extends EntityName {
        Slug(String value) {
            super(value);
        }

        @Override
        protected int maxLength() {
            return 96;
        }
    }

    static final DomainId INSECTS = new Domain("insects", EntityKind.INSECT);
    static final DomainId PLANTS = new Domain("plants", EntityKind.PLANT);

    static final EntityRef SWALLOWTAIL = new EntityRef(INSECTS, new Slug("battus-philenor"));
    static final EntityRef PAPILIONIDAE = new EntityRef(INSECTS, new Slug("papilionidae"));
    static final EntityRef PIPEVINE = new EntityRef(PLANTS, new Slug("aristolochia-californica"));
    static final EntityRef BUCKEYE = new EntityRef(PLANTS, new Slug("aesculus-californica"));
    static final EntityRef STARTHISTLE = new EntityRef(PLANTS, new Slug("centaurea-solstitialis"));

    static final PhotoId SWALLOWTAIL_PHOTO = PhotoId.of(UUID.fromString("019b2a00-1002-7000-8000-000000001002"));

    @Bean
    RelationshipGraph relationshipGraph() {
        Description eats = new Description("It munches the vine.", "The caterpillar eats only pipevine.",
                "The larva feeds on Aristolochia and stores its acids.", "Larvae sequester aristolochic acids.");
        EntityRelations insects = new Fixture(INSECTS,
                List.of(new Relation(SWALLOWTAIL, LinkKind.LARVA_EATS, PIPEVINE, eats, null),
                        new Relation(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, BUCKEYE, null, null),
                        new Relation(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, STARTHISTLE, null, PAPILIONIDAE)),
                List.of(new NodeSummary(SWALLOWTAIL, EntityKind.INSECT, DisplayName.of("Pipevine swallowtail"),
                        ScientificName.of("Battus philenor"), eats, true,
                        SWALLOWTAIL_PHOTO)));
        EntityRelations plants = new Fixture(PLANTS, List.of(),
                List.of(new NodeSummary(PIPEVINE, EntityKind.PLANT, DisplayName.of("California pipevine"),
                        ScientificName.of("Aristolochia californica"), null,
                        true, null)));
        return new RelationshipGraph(List.of(insects, plants), Resilience.noOp());
    }

    /** The console's pages: the swallowtail and the pipevine have one. */
    @Bean
    EntityRefLinker consoleLinker() {
        return ref -> ref.equals(SWALLOWTAIL) ? "/insects/battus-philenor"
                : ref.equals(PIPEVINE) ? "/plants/aristolochia-californica" : null;
    }

    /** The app's pages: the swallowtail has a card. */
    @Bean
    AppRefLinker appLinker() {
        return ref -> ref.equals(SWALLOWTAIL) ? "/app/insects/battus-philenor" : null;
    }

    /** The journal: any insect or plant can be recorded, catalogued or not. */
    @Bean
    SightingLinker sightingLinker() {
        return (ref, label, known) -> known ? "/journal/sightings/new?organism=" + ref.displayLabel()
                : "/journal/sightings/new?lookingFor=" + ref.displayLabel();
    }

    private record Fixture(DomainId domain, List<Relation> owned, List<NodeSummary> summaries)
            implements EntityRelations {

        @Override
        public Optional<EntityRef> resolve(String slug) {
            return summaries.stream().map(NodeSummary::ref).filter(r -> r.displayLabel().equals(slug)).findFirst();
        }

        @Override
        public Optional<EntityRef> named(String slug) {
            return Optional.of(new EntityRef(domain, new Slug(slug)));
        }

        @Override
        public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
            return owned.stream().filter(r -> refs.contains(r.from()) || refs.contains(r.to()));
        }

        @Override
        public Stream<NodeSummary> describe(Set<EntityRef> refs) {
            return summaries.stream().filter(s -> refs.contains(s.ref()));
        }
    }
}
