package com.naturalist.catalog;

import com.naturalist.ddd.EntityName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The questions a {@link RelationshipView} asks of the links around its focus: which, in what order, and their answers. */
class RelationshipQuestionsTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private record Domain(String value) implements DomainId {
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

    private static final EntityRef SWALLOWTAIL = ref("insects", "battus-philenor");
    private static final EntityRef PAPILIONIDAE = ref("insects", "papilionidae");
    private static final EntityRef PIPEVINE = ref("plants", "aristolochia-californica");
    private static final EntityRef BORAGE = ref("plants", "borago-officinalis");
    private static final EntityRef YARROW = ref("plants", "achillea-millefolium");
    private static final EntityRef BUCKEYE = ref("plants", "aesculus-californica");
    private static final EntityRef MONITORING = ref("plants", "pipevine-larval-monitoring");
    private static final EntityRef ACID_ONE = ref("chemistry", "aristolochic-acid-i");
    private static final EntityRef ACID_TWO = ref("chemistry", "aristolochic-acid-ii");

    private static final Description MUNCHES = words("It munches the vine.");
    private static final Description SIPS = words("It sips.");

    private static EntityRef ref(String domain, String slug) {
        return new EntityRef(new Domain(domain), new Slug(slug));
    }

    private static Description words(String text) {
        return new Description(text, text, text, text);
    }

    private static Relation link(EntityRef from, LinkKind kind, EntityRef to) {
        return new Relation(from, kind, to, null, null);
    }

    private static Relation link(EntityRef from, LinkKind kind, EntityRef to, Description why) {
        return new Relation(from, kind, to, why, null);
    }

    private static GraphNode known(EntityRef ref, String label) {
        return new GraphNode(ref, new NodeSummary(ref, EntityKind.PLANT, DisplayName.of(label), null, null, true, null));
    }

    private static GraphNode unknown(EntityRef ref) {
        return new GraphNode(ref, null);
    }

    private static RelationshipView view(EntityRef focus, List<GraphNode> nodes, Relation... links) {
        return RelationshipView.of(new Neighbourhood(focus, GraphNodeCollection.of(nodes),
                RelationCollection.of(List.of(links)), true), ref -> null, (ref, label, known) -> null);
    }

    private static boolean valid(RelationshipView view) {
        return !Observer.forClass(RelationshipQuestionsTest.class)
                .state("valid", s -> s.readModel(view, "view"))
                .observe(Level.WARN)
                .isNotValid();
    }

    @Test
    void asksOneQuestionPerKindAndDirection_whatLeadsFurthestFirst() {
        RelationshipView view = view(PIPEVINE,
                List.of(known(PIPEVINE, "California pipevine"), known(MONITORING, "Larval monitoring"),
                        known(SWALLOWTAIL, "Pipevine swallowtail"), known(ACID_ONE, "Aristolochic Acid I"),
                        known(ACID_TWO, "Aristolochic Acid II")),
                link(PIPEVINE, LinkKind.PROTECTED_BY, MONITORING),
                link(SWALLOWTAIL, LinkKind.LARVA_EATS, PIPEVINE),
                link(PIPEVINE, LinkKind.MAKES, ACID_ONE),
                link(PIPEVINE, LinkKind.MAKES, ACID_TWO));

        assertThat(view.questions()).extracting(RelationshipQuestion::key)
                .containsExactly("makes-from", "larva-eats-to", "protected-by-from");
        assertThat(view.questions()).extracting(question -> question.words().elementary())
                .containsExactly("What does it make?", "Whose young eat it?", "How do we look after it?");
        assertThat(view.questions().getFirst().answers()).extracting(RelationshipAnswer::id)
                .containsExactly("chemistry/aristolochic-acid-i", "chemistry/aristolochic-acid-ii");
        assertThat(valid(view)).isTrue();
    }

    /** Choice 2 of the plan of 2026-12-30: the rows of the table, in their order, whatever the enum's order. */
    @Test
    void everyKindAskedFromBothEnds_isInTheApprovedOrder() {
        List<Relation> links = new ArrayList<>();
        for (LinkKind kind : LinkKind.values()) {
            links.add(link(PIPEVINE, kind, BORAGE));
            links.add(link(BORAGE, kind, PIPEVINE));
        }

        RelationshipView view = view(PIPEVINE, List.of(known(PIPEVINE, "Pipevine"), known(BORAGE, "Borage")),
                links.toArray(Relation[]::new));

        assertThat(view.questions()).as("a kind with no place in the order is never asked about")
                .hasSize(2 * LinkKind.values().length);
        assertThat(view.questions()).extracting(RelationshipQuestion::key).containsExactly(
                "larva-eats-from", "drinks-nectar-from", "stores-as-armour-from", "makes-from", "stores-as-armour-to",
                "larva-eats-to", "drinks-nectar-to", "makes-to", "contains-from", "contains-to", "protected-by-from",
                "protected-by-to");
    }

    @Test
    void aLinkThatDoesNotTouchTheFocus_asksNothing() {
        RelationshipView view = view(SWALLOWTAIL,
                List.of(known(SWALLOWTAIL, "Pipevine swallowtail"), known(PIPEVINE, "Pipevine"), known(ACID_ONE, "Acid")),
                link(SWALLOWTAIL, LinkKind.LARVA_EATS, PIPEVINE),
                link(PIPEVINE, LinkKind.MAKES, ACID_ONE));

        assertThat(view.links()).hasSize(2);
        assertThat(view.questions()).extracting(RelationshipQuestion::key).containsExactly("larva-eats-from");
    }

    @Test
    void answers_cataloguedFirst_thenByLabel() {
        RelationshipView view = view(SWALLOWTAIL,
                List.of(known(SWALLOWTAIL, "Pipevine swallowtail"), unknown(BUCKEYE), known(YARROW, "Yarrow"),
                        known(BORAGE, "borage"), known(PIPEVINE, "California pipevine")),
                link(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, BUCKEYE),
                link(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, YARROW),
                link(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, PIPEVINE),
                link(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, BORAGE));

        assertThat(view.questions().getFirst().answers()).extracting(RelationshipAnswer::id).containsExactly(
                "plants/borago-officinalis", "plants/aristolochia-californica", "plants/achillea-millefolium",
                "plants/aesculus-californica");
    }

    @Test
    void aWhyEveryAnswerShares_isSaidOnce() {
        RelationshipQuestion question = nectar(SIPS, SIPS);

        assertThat(question.why()).isEqualTo(SIPS);
        assertThat(question.answers()).extracting(RelationshipAnswer::why).containsExactly(null, null);
    }

    @Test
    void whysThatDiffer_areEachTheirAnswersOwn() {
        RelationshipQuestion question = nectar(SIPS, MUNCHES);

        assertThat(question.why()).isNull();
        assertThat(question.answers()).extracting(RelationshipAnswer::why).containsExactly(SIPS, MUNCHES);
    }

    @Test
    void aWhyOnlyOneAnswerHas_isThatAnswersOwn() {
        RelationshipQuestion question = nectar(null, MUNCHES);

        assertThat(question.why()).isNull();
        assertThat(question.answers()).extracting(RelationshipAnswer::why).containsExactly(null, MUNCHES);
    }

    /** The swallowtail's one question, about the nectar of borage and of yarrow. */
    private static RelationshipQuestion nectar(Description ofBorage, Description ofYarrow) {
        RelationshipView view = view(SWALLOWTAIL,
                List.of(known(SWALLOWTAIL, "Pipevine swallowtail"), known(BORAGE, "Borage"), known(YARROW, "Yarrow")),
                link(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, BORAGE, ofBorage),
                link(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, YARROW, ofYarrow));
        assertThat(view.questions()).hasSize(1);
        return view.questions().getFirst();
    }

    @Test
    void anInheritedLink_saysWhoItComesFrom() {
        RelationshipView view = view(SWALLOWTAIL,
                List.of(known(SWALLOWTAIL, "Pipevine swallowtail"), known(BORAGE, "Borage")),
                new Relation(SWALLOWTAIL, LinkKind.DRINKS_NECTAR, BORAGE, null, PAPILIONIDAE));

        assertThat(view.questions().getFirst().answers()).extracting(RelationshipAnswer::inherited)
                .containsExactly(DisplayName.of("Papilionidae"));
    }

    @Test
    void noLinks_noQuestions() {
        RelationshipView view = view(SWALLOWTAIL, List.of(known(SWALLOWTAIL, "Pipevine swallowtail")));

        assertThat(view.questions()).isEmpty();
        assertThat(valid(view)).isTrue();
    }

    @Test
    void aLinkFromTheFocusToItself_asksNothing_andIsCounted() {
        RelationshipView view = view(SWALLOWTAIL, List.of(known(SWALLOWTAIL, "Pipevine swallowtail")),
                link(SWALLOWTAIL, LinkKind.LARVA_EATS, SWALLOWTAIL));

        assertThat(view.questions()).isEmpty();
        assertThat(counts.violationsUnder("RelationshipView.of.linkLeadsAway")).hasSize(1);
    }

    @Test
    void everyKind_isWordedFromBothEnds_noTwoAlikeAtALevel() {
        List<Description> asked = Stream.of(LinkKind.values())
                .flatMap(kind -> Stream.of(kind.askedOfFrom(), kind.askedOfTo()))
                .toList();

        assertThat(asked).hasSize(12);
        List<Function<Description, String>> levels = List.of(Description::preschool, Description::elementary,
                Description::secondary, Description::university);
        for (Function<Description, String> level : levels) {
            assertThat(asked.stream().map(level)).doesNotHaveDuplicates().allMatch(text -> text.endsWith("?"));
        }
    }

    @Test
    void labels_areTheWordsTheGraphHasAlwaysDrawn() {
        assertThat(Stream.of(LinkKind.values()).map(LinkKind::label)).containsExactlyInAnyOrder("larva eats",
                "adult drinks nectar", "stores as armour", "makes", "protected by", "contains");
        assertThat(link(SWALLOWTAIL, LinkKind.LARVA_EATS, PIPEVINE).label()).isEqualTo("larva eats");
    }

    @Test
    void invariants_refuseAnAnswerThatIsNoNode_theFocusAsAnAnswer_andAQuestionWithoutAnswers() {
        RelationshipView sound = view(SWALLOWTAIL,
                List.of(known(SWALLOWTAIL, "Pipevine swallowtail"), known(PIPEVINE, "Pipevine")),
                link(SWALLOWTAIL, LinkKind.LARVA_EATS, PIPEVINE));
        assertThat(valid(sound)).isTrue();

        assertThat(valid(asking(sound, List.of(new RelationshipAnswer("plants/nowhere", null, null))))).isFalse();
        assertThat(valid(asking(sound, List.of(new RelationshipAnswer(sound.focus(), null, null))))).isFalse();
        assertThat(valid(asking(sound, List.of()))).isFalse();
    }

    @Test
    void invariants_refuseAnAnswerWithItsOwnWhy_whenTheQuestionHasTheSharedOne() {
        Description why = new Description("p", "e", "s", "u");
        RelationshipAnswer explained = new RelationshipAnswer("plants/aristolochia-californica", why, null);
        RelationshipAnswer plain = new RelationshipAnswer("plants/aristolochia-californica", null, null);
        Description words = LinkKind.LARVA_EATS.askedOfFrom();

        assertThat(new RelationshipQuestion("larva-eats-from", words, null, List.of(explained)).sharedWhyStandsAlone())
                .isTrue();
        assertThat(new RelationshipQuestion("larva-eats-from", words, why, List.of(plain)).sharedWhyStandsAlone())
                .isTrue();
        assertThat(new RelationshipQuestion("larva-eats-from", words, why, null).sharedWhyStandsAlone()).isTrue();
        RelationshipView sound = view(SWALLOWTAIL,
                List.of(known(SWALLOWTAIL, "Pipevine swallowtail"), known(PIPEVINE, "Pipevine")),
                link(SWALLOWTAIL, LinkKind.LARVA_EATS, PIPEVINE));
        assertThat(valid(new RelationshipView(sound.focus(), sound.nodes(), sound.links(),
                List.of(new RelationshipQuestion("larva-eats-from", words, why, List.of(explained))), true))).isFalse();
    }

    private static RelationshipView asking(RelationshipView view, List<RelationshipAnswer> answers) {
        return new RelationshipView(view.focus(), view.nodes(), view.links(),
                List.of(new RelationshipQuestion("larva-eats-from", LinkKind.LARVA_EATS.askedOfFrom(), null, answers)), true);
    }
}
