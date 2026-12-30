package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.Found;
import com.naturalist.ecology.journal.LookedWhere;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import static com.naturalist.ddd.NamedValues.value;
import static org.assertj.core.api.Assertions.assertThat;

/** What the zone stakeout form refuses, and how it reads what was posted. */
class ZoneStakeoutFormTest {

    private static final String HONEY_BEE = "insects|SPECIES|apis-mellifera";

    @Test
    void wordsWithAComma_stayOneFind() {
        JournalForms.Parsed<ZoneStakeoutForm.Input> parsed =
                read(row(posted(), "tiny beetle, eating a leaf", "", "", "", ""));

        assertThat(parsed.errors()).isEmpty();
        assertThat(parsed.value().finds()).singleElement()
                .extracting(ZoneStakeoutForm.Seen::words).isEqualTo("tiny beetle, eating a leaf");
    }

    @Test
    void aRow_isReadStripped_withItsNamePlaceAndCount() {
        ZoneStakeoutForm.Input input = read(row(posted(), "  striped  ", HONEY_BEE, "apis mellifera", "IN_THE_AIR",
                " 3 ")).value();

        assertThat(input.finds()).containsExactly(new ZoneStakeoutForm.Seen(bee(), "striped", LookedWhere.IN_THE_AIR,
                3));
    }

    @Test
    void aRowLeftBlank_isIgnored() {
        JournalForms.Parsed<ZoneStakeoutForm.Input> parsed =
                read(row(row(posted(), "", "", "", "", ""), "ant", "", "", "", ""));

        assertThat(parsed.errors()).isEmpty();
        assertThat(parsed.value().finds()).hasSize(1);
    }

    @Test
    void aBlankCount_isNoCount_andBlankWordsAreNoWords() {
        ZoneStakeoutForm.Input input = read(row(posted(), " ", HONEY_BEE, "", "", " ")).value();

        assertThat(input.finds()).containsExactly(new ZoneStakeoutForm.Seen(bee(), null, null, null));
    }

    @Test
    void noZone_isRefused() {
        MultiValueMap<String, String> posted = posted();
        posted.set("zone", "");

        assertThat(read(posted).errors()).containsExactly("Pick the zone you watched.");
    }

    @Test
    void aNameTypedAndNotPicked_isRefused() {
        assertThat(read(row(posted(), "", "", "beetle", "", "")).errors())
                .containsExactly("Pick \"beetle\" from the list, or put it in your own words.");
    }

    @Test
    void aNameTypedAndNotPicked_besideWords_isRefused() {
        assertThat(read(row(posted(), "shiny, on a leaf", "", "beetle", "", "")).errors())
                .containsExactly("Pick \"beetle\" from the list, or clear it and keep your own words.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"place", "count"})
    void onlyAPlaceOrACount_isRefused(String only) {
        MultiValueMap<String, String> posted = only.equals("place")
                ? row(posted(), "", "", "", "IN_A_TREE", "")
                : row(posted(), "", "", "", "", "2");

        assertThat(read(posted).errors()).containsExactly("Say what you saw, in your own words or by its name.");
    }

    @Test
    void wordsTooLong_areRefused() {
        String words = "x".repeat(Found.Spotted.MAX_WORDS_LENGTH + 1);

        assertThat(read(row(posted(), words, "", "", "", "")).errors())
                .containsExactly("Your words for something you saw can be at most 200 characters.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "lots"})
    void aCountThatIsNotAWholeNumber_isRefused(String count) {
        assertThat(read(row(posted(), "ant", "", "", "", count)).errors())
                .containsExactly("How many you saw must be a whole number, 1 or more, or left blank.");
    }

    @Test
    void twoIdenticalRows_areRefused() {
        assertThat(read(row(row(posted(), "ant", "", "", "", "1"), "ant", "", "", "", "2")).errors())
                .containsExactly("You listed \"ant\" twice in the same place. Keep one and change how many.");
    }

    @Test
    void theSameThingInTwoPlaces_isTwoFinds() {
        assertThat(read(row(row(posted(), "ant", "", "", "IN_A_TREE", ""), "ant", "", "", "IN_THE_SOIL", "")).value()
                .finds()).hasSize(2);
    }

    @Test
    void aPlaceTheFormDoesNotOffer_isRefused() {
        assertThat(read(row(posted(), "ant", "", "", "ON_THE_MOON", "")).errors())
                .containsExactly("Pick where you looked from the list.");
    }

    @Test
    void nothingPosted_isRefusedInWords() {
        assertThat(ZoneStakeoutForm.of(new LinkedMultiValueMap<>()).read(ref -> null).errors()).containsExactly(
                "Say when the stakeout began.", "Say how many minutes you watched.", "Pick the zone you watched.");
    }

    private static EntityRef bee() {
        return new EntityRef(new InsectsDomain(), InsectSpeciesName.of("apis-mellifera"));
    }

    private static JournalForms.Parsed<ZoneStakeoutForm.Input> read(MultiValueMap<String, String> posted) {
        return ZoneStakeoutForm.of(posted).read(encoded -> HONEY_BEE.equals(encoded) ? bee() : null);
    }

    private static MultiValueMap<String, String> posted() {
        MultiValueMap<String, String> posted = new LinkedMultiValueMap<>();
        posted.set("startedOn", "2026-06-01T10:00");
        posted.set("minutes", "10");
        posted.set("zone", value(TestZoneIdentifiers.Zone.Backyard.id).toString());
        return posted;
    }

    private static MultiValueMap<String, String> row(MultiValueMap<String, String> posted, String words, String ref,
                                                     String typed, String where, String count) {
        posted.add("spottedWords", words);
        posted.add("spottedRef", ref);
        posted.add("spottedTyped", typed);
        posted.add("spottedWhere", where);
        posted.add("spottedCount", count);
        return posted;
    }
}
