package com.naturalist.clues;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.GraphFocus;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.WebAddress;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.observability.ObserverCounts;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CluesInvariantsTest {

    private static final Observer observer = Observer.forClass(CluesInvariantsTest.class);

    private static final Description WORDS = new Description("a", "b", "c", "d");
    private static final WebAddress RECORD = WebAddress.of("https://eol.org/records/R20-PK1");
    private static final ClueCredit CREDIT = new ClueCredit("A dataset", null, "A collection", null, RECORD);
    private static final EntityRef BEE = new EntityRef(new Domain("insects"), InsectSpeciesName.of("apis-mellifera"));

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private record Domain(String value) implements DomainId {
    }

    private static ClueAnswer answer(@Nullable EntityRef ref, Boolean focusable, Integer records,
                                     @Nullable Description invitation) {
        return new ClueAnswer(ref, focusable, DisplayName.of("Western honey bee"), ScientificName.of("Apis mellifera"), WORDS, records, invitation, CREDIT);
    }

    private static Clue clue() {
        return new Clue(ClueKind.EATEN_BY, WORDS, answer(BEE, true, 1, null));
    }

    private static List<String> violations(ReadModel model) {
        return observer.forMethod("violations").observable(model, "model").violations().stream()
                .map(Constraint::name)
                .map(name -> name.substring(name.lastIndexOf('.') + 1)).toList();
    }

    @Test
    void valid() {
        assertThat(violations(new Clues(GraphFocus.of("insects/apis-mellifera"), List.of(clue()), true))).isEmpty();
        assertThat(violations(new Clues(GraphFocus.of("insects/apis-mellifera"), List.of(), false))).isEmpty();
        assertThat(violations(answer(null, false, 1, WORDS))).isEmpty();
        assertThat(violations(new ClueCredit("iNaturalist observation 1", RECORD, "A collection", RECORD, RECORD))).isEmpty();
    }

    @Test
    void clues_atMostThree_andNoneWhenIncomplete() {
        assertThat(violations(new Clues(GraphFocus.of("insects/apis-mellifera"), Collections.nCopies(4, clue()), true)))
                .contains("atMostThree");
        assertThat(violations(new Clues(GraphFocus.of("insects/apis-mellifera"), List.of(clue()), false)))
                .contains("noCluesUnlessComplete");
        assertThat(violations(new Clues(GraphFocus.of(" "), List.of(), null))).contains("focus", "complete");
    }

    @Test
    void clues_aMissingListOrClue_isEmptyAndCounted() {
        assertThat(new Clues(GraphFocus.of("insects/apis-mellifera"), null, true).clues()).isEmpty();
        assertThat(new Clues(GraphFocus.of("insects/apis-mellifera"), Arrays.asList(clue(), null), true).clues()).isEmpty();
        assertThat(counts.violations("Clues.constructor.clues")).isNotEmpty();
    }

    @Test
    void clue_needsItsParts() {
        assertThat(violations(new Clue(null, null, null))).contains("kind", "prompt", "answer");
    }

    @Test
    void answer_isEitherCataloguedOrAnInvitation() {
        assertThat(violations(answer(null, false, 1, null))).containsExactly("cataloguedOrInvited");
        assertThat(violations(answer(BEE, false, 1, WORDS))).containsExactly("cataloguedOrInvited");
        assertThat(violations(answer(null, true, 1, WORDS))).containsExactly("focusableOnlyWhenCatalogued");
        assertThat(violations(answer(BEE, true, 0, null))).containsExactly("records");
        assertThat(violations(answer(BEE, null, 1, null))).containsExactly("focusable");
    }

    @Test
    void credit_needsWordsACollectorAndTheRecord() {
        assertThat(violations(new ClueCredit(" ", WebAddress.of("javascript:alert(1)"), " ",
                WebAddress.of("javascript:alert(2)"), null)))
                .containsExactlyInAnyOrder("original", "originalLink", "collector", "collectorLink", "record");
    }
}
