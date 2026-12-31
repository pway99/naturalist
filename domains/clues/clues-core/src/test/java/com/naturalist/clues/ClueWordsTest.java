package com.naturalist.clues;

import com.naturalist.catalog.OrganismGroup;
import com.naturalist.fieldnotes.Description;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Every cell of the approved words, letter for letter. */
class ClueWordsTest {

    private static final String PROMPTS = """
            EATEN_BY | [hint] was found eating one. What was it?    | [hint] has been recorded eating one. What was it?       | [hint] has been recorded feeding on it. What was it?          | [hint] is on record as a consumer of this species. Which?
            FLOWERS  | It was found on a flower. Which one?          | It has been recorded at a flower. Which one?            | It has been recorded visiting a plant's flowers. Which plant? | A floral visit is on record. To which plant?
            YOUNG_ON | Its babies were found on a plant. Which one?  | Its young have been recorded on a plant. Which one?     | Its larvae have been recorded on a plant. Which one?          | A larval host plant is on record. Which?
            VISITORS | [hint] was found on its flowers. What was it? | [hint] has been recorded at its flowers. What was it?   | [hint] has been recorded visiting its flowers. What was it?   | [hint] is on record as a floral visitor. Which?
            YOUNG_OF | Babies were found on it. Whose were they?     | The young of [hint] have been recorded on it. Whose?    | The larvae of [hint] have been recorded on it. Whose?         | It is on record as the larval host of [hint]. Which?
            EATS     | It was found eating [hint]. What was it?      | It has been recorded eating [hint]. What was it?        | It has been recorded feeding on [hint]. What was it?          | [hint] is on record in its diet. Which?
            """;

    private static final String HINTS = """
            INSECT   | something with six legs   | something with six legs   | an insect   | an insect (Insecta)
            ARACHNID | something with eight legs | something with eight legs | an arachnid | an arachnid (Arachnida)
            BIRD     | something with feathers   | something with feathers   | a bird      | a bird (Aves)
            REPTILE  | something with scales     | something with scales     | a reptile   | a reptile (Reptilia)
            NONE     | something                 | something                 | something   | an organism
            """;

    private static String[] row(String table, String first) {
        return table.lines().map(line -> line.split("\\|"))
                .filter(cells -> cells[0].strip().equals(first))
                .map(cells -> Stream.of(cells).map(String::strip).toArray(String[]::new))
                .findFirst().orElseThrow();
    }

    private static String filled(String cell, String hint) {
        String text = cell.replace("[hint]", hint);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static Stream<String> levels(Description words) {
        return Stream.of(words.preschool(), words.elementary(), words.secondary(), words.university());
    }

    @ParameterizedTest
    @EnumSource(ClueKind.class)
    void prompt_everyKindAndHint(ClueKind kind) {
        String[] prompt = row(PROMPTS, kind.name());
        for (OrganismGroup group : new OrganismGroup[]{OrganismGroup.INSECT, OrganismGroup.ARACHNID, OrganismGroup.BIRD,
                OrganismGroup.REPTILE, null}) {
            String[] hint = row(HINTS, group == null ? "NONE" : group.name());

            assertThat(ClueWords.prompt(kind, group)).isEqualTo(new Description(
                    filled(prompt[1], hint[1]), filled(prompt[2], hint[2]),
                    filled(prompt[3], hint[3]), filled(prompt[4], hint[4])));
        }
    }

    @ParameterizedTest
    @EnumSource(value = ClueKind.class, names = {"FLOWERS", "YOUNG_ON"})
    void prompt_ofAPlant_needsNoHint(ClueKind kind) {
        assertThat(ClueWords.prompt(kind, OrganismGroup.PLANT)).isEqualTo(ClueWords.prompt(kind, null));
    }

    @Test
    void prompt_readsAsASentence() {
        assertThat(ClueWords.prompt(ClueKind.EATEN_BY, OrganismGroup.ARACHNID)).isEqualTo(new Description(
                "Something with eight legs was found eating one. What was it?",
                "Something with eight legs has been recorded eating one. What was it?",
                "An arachnid has been recorded feeding on it. What was it?",
                "An arachnid (Arachnida) is on record as a consumer of this species. Which?"));
    }

    @ParameterizedTest
    @EnumSource(ClueKind.class)
    void prompt_startsWithACapital_andLeavesNoHintOpen(ClueKind kind) {
        for (OrganismGroup group : OrganismGroup.values()) {
            assertThat(levels(ClueWords.prompt(kind, group)))
                    .allMatch(text -> Character.isUpperCase(text.charAt(0)))
                    .noneMatch(text -> text.contains("["));
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            EATEN_BY | It was found eating one.                | It has been recorded eating one.              | It has been recorded feeding on this species.  | Recorded as a consumer of this species.
            FLOWERS  | It was found on this flower.            | It has been recorded at these flowers.        | It has been recorded visiting these flowers.   | Floral visits to this plant are on record.
            YOUNG_ON | Its babies were found on this plant.    | Its young have been recorded on this plant.   | Its larvae have been recorded on this plant.   | Recorded as a larval host plant.
            VISITORS | It was found on the flowers.            | It has been recorded at the flowers.          | It has been recorded visiting the flowers.     | Recorded as a floral visitor.
            YOUNG_OF | Its babies were found on this plant.    | Its young have been recorded on this plant.   | Its larvae have been recorded on this plant.   | Recorded with this plant as its larval host.
            EATS     | It was found eating this.               | It has been recorded eating this.             | It has been recorded feeding on this.          | Recorded in its diet.
            """)
    void says_everyKind(ClueKind kind, String wonder, String relationships, String mechanism, String science) {
        assertThat(ClueWords.says(kind)).isEqualTo(new Description(wonder, relationships, mechanism, science));
    }

    @Test
    void invitation_everyLevel() {
        assertThat(ClueWords.invitation()).isEqualTo(new Description(
                "This one is not in our book yet. Do any live near you?",
                "Not catalogued yet. Does it live near you?",
                "Not catalogued yet. A sighting would be the first here.",
                "Not catalogued yet. A sighting would be its first record here."));
    }
}
