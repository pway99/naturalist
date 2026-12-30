package com.naturalist.ecology.console;

import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The journal templates' copy: what they say about conditions, counts and thin data, rendered directly. */
class JournalTemplateTest {

    private static String render(String template, Map<String, Object> model) {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(template, model, output);
        return output.toString();
    }

    @Test
    void conditions_withNoneRecorded_saysSo() {
        String html = render("ecology/conditions.jte", Map.of("box", new JournalViews.ConditionsBox(null, null, null, null)));

        assertThat(html).contains("No conditions recorded");
    }

    @Test
    void conditions_withASoilTemperature_alwaysNamesTheDepth() {
        String html = render("ecology/conditions.jte", Map.of("box", new JournalViews.ConditionsBox("backyard",
                "soil temperature at 10 in", "29.3 °C", "read by backyard-ec at 6 Apr 2026, 1:00 PM")));

        assertThat(html).contains("soil temperature at 10 in").contains("29.3 °C").contains("backyard")
                .doesNotContain("No conditions recorded");
        assertThat(html.split("soil temperature at", -1)).as("the phrase is written once").hasSize(2);
    }

    @Test
    void pattern_belowTheMinimum_saysTooLittleToGoOn_andNeverCallsASightingAPreference() {
        String html = render("ecology/pattern.jte", Map.of("pattern", new JournalViews.PatternPage("apis mellifera",
                false, 2, "6 Apr 2026", "9 Apr 2026",
                List.of(new JournalViews.GroupLine("backyard", 2,
                        List.of(new JournalViews.Link("Honey bee · 6 Apr 2026, 1:30 PM", "/journal/sightings/x")))),
                List.of(), List.of(new JournalViews.RateLine("backyard", "6.0", "10 minutes", List.of())),
                List.of(new JournalViews.Link("Honey bee · 6 Apr 2026, 1:30 PM", "/journal/sightings/x")), false)));

        assertThat(html).contains("Too little to go on yet").contains("Where you saw it")
                .contains("per 10 minutes while watching").doesNotContain("prefer")
                .contains("Entries behind this").doesNotContain("#1");
    }

    @Test
    void pattern_ofOneParticipant_calls_theRate_visitorsPerTenMinutes() {
        String html = render("ecology/pattern.jte", Map.of("pattern", new JournalViews.PatternPage("borage",
                true, 6, "", "", List.of(), List.of(),
                List.of(new JournalViews.RateLine("backyard", "6.0", "10 minutes", List.of())), List.of(), true)));

        assertThat(html).contains("6.0 visitors per 10 minutes");
    }

    @Test
    void placeFields_offerSelectsWithTheChosenValuesSelected() {
        String html = render("ecology/placeFields.jte", Map.of("places", new JournalViews.PlaceChoices(true,
                        "backyard", "backyard-north", List.of(new JournalViews.Choice("backyard", "backyard"),
                                new JournalViews.Choice("box-1", "box 1")),
                        List.of(new JournalViews.SubZoneChoice("backyard-north", "backyard north", "backyard")),
                        true, false),
                "then", "sighting"));

        assertThat(html).contains("<select name=\"zone\">").contains("<select name=\"subZone\">")
                .contains("None").contains("backyard: backyard north")
                .containsPattern("value=\"backyard\"\\s+selected")
                .doesNotContain("type=\"text\"");
    }

    @Test
    void placeFields_offerToAddAZone_onlyWhenAsked() {
        String offered = render("ecology/placeFields.jte", Map.of("places",
                new JournalViews.PlaceChoices(false, "", "", List.of(), List.of(), true, false), "then", "sighting"));
        String edit = render("ecology/placeFields.jte", Map.of("places",
                new JournalViews.PlaceChoices(false, "", "", List.of(), List.of(), false, false), "then", "sighting"));

        assertThat(offered).contains("href=\"/zones/new?then=sighting\"");
        assertThat(edit).doesNotContain("Add a zone");
    }

    @Test
    void placeFields_withNoZones_saysSoInOneLine() {
        String html = render("ecology/placeFields.jte", Map.of("places",
                new JournalViews.PlaceChoices(false, "", "", List.of(), List.of(), false, false)));

        assertThat(html).contains("Your garden has no zones yet, so conditions can't be looked up.")
                .doesNotContain("<select");
    }

    @Test
    void pattern_withEnough_hasNoCaveat() {
        String html = render("ecology/pattern.jte", Map.of("pattern", new JournalViews.PatternPage("apis mellifera",
                true, 6, "", "", List.of(), List.of(), List.of(), List.of(), false)));

        assertThat(html).doesNotContain("Too little to go on yet");
    }

    @Test
    void notFound_namesNothing() {
        String html = render("ecology/not-found.jte", Map.of());

        assertThat(html).contains("There is no such entry in your journal.");
    }

    @Test
    void editForm_hasNoPhotoInput() {
        String html = render("ecology/sightingForm.jte", Map.of("form", sightingForm(false)));

        assertThat(html).contains("multipart/form-data").doesNotContain("name=\"photos\"");
    }

    @Test
    void newForm_hasAPhotoInput_withoutCapture() {
        String html = render("ecology/sightingForm.jte", Map.of("form", sightingForm(true)));

        assertThat(html).contains("<input type=\"file\" name=\"photos\" accept=\"image/*\" multiple class=\"journal-other-photos\">")
                .doesNotContain("capture");
    }

    private static JournalViews.SightingForm sightingForm(boolean photos) {
        return new JournalViews.SightingForm("/journal/sightings/new", "Record a sighting", "/journal",
                "2026-01-02T10:00", List.of(), List.of(),
                new JournalViews.PlaceChoices(false, "", "", List.of(), List.of(), false, false), "", List.of(), List.of(),
                photos, false, "");
    }
}
