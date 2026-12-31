package com.naturalist.catalog;

import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.photos.PhotoId;
import com.naturalist.resilience.Resilience;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.observability.ObserverCounts;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link GraphQuery} and the {@link RelationshipView} it answers: how an entry is named and kinded in words, which
 * entries can be the focus, and how a focus is resolved or refused. The console's {@code /graph} and the API's
 * {@code /api/v1/graph} both answer from it.
 */
class GraphQueryTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    /** A domain that names a natural kind, or none ({@link DomainId#naturalKind()}). */
    private record Domain(String value, @Nullable EntityKind naturalKind) implements DomainId {
    }

    private static final class Slug extends EntityName {
        private Slug(String value) {
            super(value);
        }

        @Override
        protected int maxLength() {
            return 96;
        }
    }

    private static final DomainId INSECTS = new Domain("insects", EntityKind.INSECT);
    private static final DomainId PLANTS = new Domain("plants", EntityKind.PLANT);
    private static final DomainId FUNGI = new Domain("fungi", null);

    private static final EntityRef SWALLOWTAIL = ref(INSECTS, "battus-philenor");
    private static final EntityRef PIPEVINE = ref(PLANTS, "aristolochia-californica");
    private static final EntityRef BUCKEYE = ref(PLANTS, "aesculus-californica");
    private static final EntityRef MYCORRHIZA = ref(FUNGI, "glomus-mosseae");
    private static final EntityRef TROIDINI = ref(INSECTS, "troidini");

    private static final Description EATS = new Description("It munches the vine.", "The caterpillar eats pipevine.",
            "The larva feeds on Aristolochia.", "Larvae sequester aristolochic acids.");

    private static final PhotoId PHOTO = PhotoId.create();

    private static final EntityRefLinker LINKER = ref -> "/" + ref.domain().value() + "/" + ref.displayLabel();
    /** Says back what it was asked, and that a fungus cannot be recorded. */
    private static final SightingLinker SIGHTINGS = (ref, label, known) ->
            ref.domain().value().equals("fungi") ? null : "/seen?" + NamedValues.value(label) + "&known=" + known;

    private static EntityRef ref(DomainId domain, String slug) {
        return new EntityRef(domain, new Slug(slug));
    }

    private record Provider(DomainId domain, List<Relation> owned, List<NodeSummary> summaries)
            implements EntityRelations {

        @Override
        public Optional<EntityRef> resolve(String slug) {
            return summaries.stream().map(NodeSummary::ref).filter(r -> r.displayLabel().equals(slug)).findFirst();
        }

        @Override
        public Optional<EntityRef> named(String slug) {
            return Optional.of(ref(domain, slug));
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

    /**
     * The swallowtail eats the pipevine (catalogued), drinks from the buckeye (not catalogued), is protected by a
     * fungus whose domain names no natural kind, and stores the buckeye as armour by a link it inherits from its tribe,
     * which is no node. Only the first two make sense in nature: the others are here for their shape.
     */
    private static GraphQuery query() {
        EntityRelations insects = new Provider(INSECTS,
                List.of(new Relation(SWALLOWTAIL, LinkKind.LARVA_EATS, PIPEVINE, EATS, null),
                        new Relation(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, BUCKEYE, null, null),
                        new Relation(SWALLOWTAIL, LinkKind.PROTECTED_BY, MYCORRHIZA, null, null),
                        new Relation(SWALLOWTAIL, LinkKind.STORES_AS_ARMOUR, BUCKEYE, null, TROIDINI)),
                List.of(new NodeSummary(SWALLOWTAIL, EntityKind.INSECT, DisplayName.of("Pipevine swallowtail"),
                        ScientificName.of("Battus philenor"), EATS, true,
                        PHOTO)));
        EntityRelations plants = new Provider(PLANTS, List.of(),
                List.of(new NodeSummary(PIPEVINE, EntityKind.PLANT, DisplayName.of("California pipevine"),
                        ScientificName.of("Aristolochia californica"), null,
                        true, null)));
        EntityRelations fungi = new Provider(FUNGI, List.of(), List.of());
        return new GraphQuery(new RelationshipGraph(List.of(insects, plants, fungi), Resilience.noOp()), LINKER, SIGHTINGS);
    }

    private static RelationshipNode node(RelationshipView view, String id) {
        return view.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void around_catalogued_focusFirst_describedByItsDomain() {
        RelationshipView view = query().around(GraphFocus.of("insects/battus-philenor")).orElseThrow();

        assertThat(view.focus()).isEqualTo("insects/battus-philenor");
        RelationshipNode focus = view.nodes().getFirst();
        assertThat(focus).isEqualTo(new RelationshipNode("insects/battus-philenor", EntityKind.INSECT, "Insect",
                DisplayName.of("Pipevine swallowtail"),
                ScientificName.of("Battus philenor"), EATS, true, true, "/insects/battus-philenor", PHOTO,
                "/seen?Pipevine swallowtail&known=true"));
        assertThat(view.links()).contains(new RelationshipLink("insects/battus-philenor",
                "plants/aristolochia-californica", "larva eats", EATS, null));
    }

    @Test
    void around_uncatalogued_readFromItsSlug_focusableWhenItsDomainNamesAKind() {
        RelationshipView view = query().around(GraphFocus.of("insects/battus-philenor")).orElseThrow();

        assertThat(node(view, "plants/aesculus-californica")).isEqualTo(new RelationshipNode(
                "plants/aesculus-californica", EntityKind.PLANT, "Plant", DisplayName.of("Aesculus californica"), null, null, false,
                true, null, null, "/seen?Aesculus californica&known=false"));
        assertThat(node(view, "fungi/glomus-mosseae")).isEqualTo(new RelationshipNode(
                "fungi/glomus-mosseae", null, "Entry", DisplayName.of("Glomus mosseae"), null, null, false, false, null,
                null, null));
    }

    @Test
    void around_inheritedLink_namesItsOwner_bySlugWhenNotANode() {
        RelationshipView view = query().around(GraphFocus.of("insects/battus-philenor")).orElseThrow();

        assertThat(view.links()).contains(new RelationshipLink("insects/battus-philenor",
                "plants/aesculus-californica", "stores as armour", null, DisplayName.of("Troidini")));
    }

    @Test
    void around_uncataloguedEntryALinkTouches_canBeTheFocus() {
        RelationshipView view = query().around(GraphFocus.of("plants/aesculus-californica")).orElseThrow();

        assertThat(view.focus()).isEqualTo("plants/aesculus-californica");
        assertThat(view.nodes().getFirst().known()).isFalse();
    }

    @Test
    void around_nameNothingTouches_isEmpty_countedAsExpectedTraffic() {
        assertThat(query().around(GraphFocus.of("insects/unobtainium"))).isEmpty();

        assertThat(counts.violations("GraphQuery.around.focusResolvable")).hasSize(1);
    }

    @Test
    void around_unknownDomain_isEmpty() {
        assertThat(query().around(GraphFocus.of("molluscs/helix-aspersa"))).isEmpty();
    }

    @Test
    void around_malformedFocus_isRefused() {
        assertThatThrownBy(() -> query().around(GraphFocus.of("Not A Focus"))).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> query().around(GraphFocus.of("insects/" + "a".repeat(GraphFocus.MAX_LENGTH))))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void featured_isTheDefaultFocus() {
        RelationshipView view = query().featured().orElseThrow();

        assertThat(view.focus()).isEqualTo(NamedValues.value(GraphFocus.DEFAULT));
    }
}
