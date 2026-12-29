package com.naturalist.zone.console;

import com.naturalist.spring.console.ConsoleSliceTemplates;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ZoneConsoleTemplateTest {

    private static String render(String template, Map<String, Object> params) {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(template, params, output);
        return output.toString();
    }

    @Test
    void list_rendersNamesTypeLabelsAndWhoSeesIt() {
        ZoneViews.ListPage page = new ZoneViews.ListPage(
                List.of(new ZoneViews.Row("id-1", "Front Yard Meadow", "Border", "Just me", ""),
                        new ZoneViews.Row("id-2", "Backyard", "In-ground bed", "Everyone", "")),
                List.of(new ZoneViews.Row("id-3", "Pond", "Border", "Everyone", "Delia Durrell")));

        String html = render("zone/list.jte", Map.of("page", page));

        assertThat(html).contains("Front Yard Meadow").contains("Backyard").contains("Pond");
        assertThat(html).contains("Border").contains("In-ground bed");
        assertThat(html).contains("Just me").contains("Everyone");
        assertThat(html).contains("Shared with everyone by other naturalists").contains("Delia Durrell");
        assertThat(html).contains("href=\"/zones/id-1\"").contains("href=\"/zones/new\"");
    }

    @Test
    void list_withNothingShared_hasNoSharedSection() {
        String html = render("zone/list.jte", Map.of("page", new ZoneViews.ListPage(List.of(), List.of())));

        assertThat(html).contains("You have no zones yet.").doesNotContain("Shared with everyone by other naturalists");
    }

    @Test
    void zone_asOwner_rendersTheNameTypeSharingAndControls() {
        ZoneViews.ZonePage zone = new ZoneViews.ZonePage("id-1", "Front Yard Meadow", "Border", "Just me", "", true,
                "Front Yard Meadow", ZoneViews.typeChoices(ZoneType.BORDER),
                ZoneViews.sharingChoices(ZoneSharing.PRIVATE), List.of(), List.of(), "", "2026-12-15", "2026-12-15", List.of());

        String html = render("zone/zone.jte", Map.of("zone", zone, "csrfParam", "_csrf", "csrfToken", "tok"));

        assertThat(html).contains("<h1>Front Yard Meadow</h1>").contains("Border").contains("Just me");
        assertThat(html).contains("Raised bed").contains("In-ground bed");
        assertThat(html).contains("Everyone")
                .contains("Everyone means every naturalist signed in to this site");
        assertThat(html).contains("action=\"/zones/id-1/name\"").contains("action=\"/zones/id-1/sharing\"");
        assertThat(html).contains("name=\"_csrf\" value=\"tok\"");
    }

    @Test
    void zone_asVisitor_namesTheOwnerAndHasNoControls() {
        ZoneViews.ZonePage zone = new ZoneViews.ZonePage("id-3", "Pond", "Border", "Everyone", "Delia Durrell", false,
                "Pond", List.of(), List.of(), List.of(), List.of(), "", "2026-12-15", "2026-12-15", List.of());

        String html = render("zone/zone.jte", Map.of("zone", zone));

        assertThat(html).contains("<h1>Pond</h1>").contains("Everyone").contains("Owned by Delia Durrell");
        // no form or link of the zone's own (/zones/id-3/...); the journal's network page is not a control
        assertThat(html).doesNotContain("\"/zones/id-3/").contains("\"/journal/zones/id-3/network\"");
    }

    @Test
    void zone_rendersTheGalleryByDay_andTheUploadFormForTheOwner() {
        ZoneViews.ZonePage zone = new ZoneViews.ZonePage("id-1", "Meadow", "Border", "Just me", "", true, "Meadow",
                ZoneViews.typeChoices(ZoneType.BORDER), ZoneViews.sharingChoices(ZoneSharing.PRIVATE), List.of(),
                List.of(new ZoneViews.Day("2026-05-14", "14 May 2026", List.of(new ZoneViews.PhotoTile(
                        "/zones/id-1/photos/p-1", "/zones/id-1/photos/p-1/tile", "/zones/id-1/photos/p-1/delete")))),
                "2 of 3 photos could not be added.", "2026-05-01", "2026-12-15",
                List.of(new ZoneViews.Next("/journal/sightings/new?zone=id-1", "Record a sighting here")));

        String html = render("zone/zone.jte", Map.of("zone", zone, "csrfParam", "_csrf", "csrfToken", "tok"));

        assertThat(html).contains("datetime=\"2026-05-14\"").contains("14 May 2026");
        assertThat(html).contains("href=\"/zones/id-1/photos/p-1\" data-photo-view");
        assertThat(html).contains("src=\"/zones/id-1/photos/p-1/tile\"");
        assertThat(html).contains("action=\"/zones/id-1/photos/p-1/delete\"");
        assertThat(html).contains("2 of 3 photos could not be added.");
        assertThat(html).contains("href=\"/journal/sightings/new?zone=id-1\"").contains("Record a sighting here");
        assertThat(html).contains("action=\"/zones/id-1/photos\"").contains("enctype=\"multipart/form-data\"");
        assertThat(html).contains("name=\"photos\"").contains("max=\"2026-12-15\"").contains("value=\"2026-05-01\"");
    }

    @Test
    void newForm_rendersErrorsAndTheTypeChoices() {
        ZoneViews.NewForm form = new ZoneViews.NewForm("Meadow", "BORDER", "sighting", List.of("Fix it"),
                ZoneViews.typeChoices(ZoneType.BORDER), "2026-05-01", "2026-12-15");

        String html = render("zone/new.jte", Map.of("form", form));

        assertThat(html).contains("Fix it").contains("value=\"Meadow\"").contains("name=\"then\" value=\"sighting\"");
        assertThat(html).contains("Apiary").contains("Container");
        assertThat(html).contains("enctype=\"multipart/form-data\"").contains("name=\"photos\"")
                .contains("name=\"takenOn\" value=\"2026-05-01\"");
    }

    @Test
    void notFound_saysNothingAboutTheZone() {
        String html = render("zone/not-found.jte", Map.of());

        assertThat(html).contains("Not one of your zones").contains("href=\"/zones\"");
    }

    @Test
    void choices_markTheOneSelected_andNoneBeforeOneIsChosen() {
        assertThat(ZoneViews.typeChoices()).hasSize(ZoneType.values().length).noneMatch(ZoneViews.Choice::selected);
        assertThat(ZoneViews.typeChoices(ZoneType.BORDER)).filteredOn(ZoneViews.Choice::selected).singleElement()
                .extracting(ZoneViews.Choice::value).isEqualTo("BORDER");
        assertThat(ZoneViews.typeChoices(null)).isEqualTo(ZoneViews.typeChoices());
        assertThat(ZoneViews.sharingChoices(null)).hasSize(ZoneSharing.values().length)
                .noneMatch(ZoneViews.Choice::selected);
    }
}
