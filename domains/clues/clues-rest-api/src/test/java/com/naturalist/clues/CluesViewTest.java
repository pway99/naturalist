package com.naturalist.clues;

import com.naturalist.catalog.AppLinks;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.GraphFocus;
import com.naturalist.ddd.WebAddress;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CluesViewTest {

    private static final Observer observer = Observer.forClass(CluesViewTest.class);

    private static final Description WORDS = new Description("One.", "Two.", "Three.", "Four.");

    private static final AppLinks LINKS = new AppLinks(ref -> null, List.of());

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void aBrokenClue_isCountedAndLeftOut_andTheOthersStand() {
        Clues clues = new Clues(GraphFocus.of("insects/apis-mellifera"), List.of(clue("Bombus"), clue(" ")), true);

        CluesView view = CluesView.of(clues, LINKS);

        assertThat(view.clues()).extracting(clue -> clue.answer().label()).containsExactly(DisplayName.of("Bombus"));
        assertThat(observer.forMethod("aBrokenClue_isCountedAndLeftOut_andTheOthersStand")
                .observable(view, "view").violations()).isEmpty();
        assertThat(counts.violationsUnder("CluesView.of")).isNotEmpty();
    }

    @Test
    void noCluesAtAll_isRefused() {
        assertThatThrownBy(() -> CluesView.of(null, LINKS)).isInstanceOf(InvariantViolationException.class);
    }

    /** An answer that says it could not look must not show clues. */
    @Test
    void cluesWithAFailedLookup_areRefused() {
        Clues clues = new Clues(GraphFocus.of("insects/apis-mellifera"), List.of(clue("Bombus")), false);

        assertThatThrownBy(() -> CluesView.of(clues, LINKS)).isInstanceOf(InvariantViolationException.class);
    }

    /** The app chooses its words by these, so a renamed kind must not change them. */
    @Test
    void everyKind_isGivenAsASlug() {
        assertThat(Arrays.stream(ClueKind.values()).map(CluesViewTest::slug))
                .containsExactly("eaten-by", "flowers", "young-on", "visitors", "young-of", "eats");
    }

    private static String slug(ClueKind kind) {
        Clues clues = new Clues(GraphFocus.of("insects/apis-mellifera"), List.of(new Clue(kind, WORDS, clue("Bombus").answer())), true);
        return CluesView.of(clues, LINKS).clues().getFirst().kind();
    }

    private static Clue clue(String label) {
        return new Clue(ClueKind.EATS, WORDS, new ClueAnswer(null, false, DisplayName.of(label), ScientificName.of("Bombus vosnesenskii"), WORDS, 1, WORDS,
                new ClueCredit("A dataset", null, "A collection", null, WebAddress.of("https://eol.org/records/R1"))));
    }
}
