package com.naturalist.garden;

import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneTestContext;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class GardenConsoleTemplateTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 8, 14);

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private GardenTestContext context() {
        return GardenTestContext.create(nte);
    }

    /** The titles the controller looks up in one read: the fixture zones' own. */
    private Map<ZoneId, String> titles(Set<ZoneId> zones) {
        return ZoneTestContext.create(nte).zoneQuery().info().findByNameSet(zones).stream()
                .collect(Collectors.toMap(ZoneInfo::id, info -> NamedValues.value(info.name())));
    }

    private static String render(String template, Map<String, Object> params) {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(template, params, output);
        return output.toString();
    }

    @Test
    void list_rendersEveryZoneSomethingWasPlantedIn() {
        GardenTestContext ctx = context();
        List<PlantedZone> plantedZones = ctx.plantingQuery().findPage(PageRequest.console(0)).content()
                .stream()
                .map(Planting::zone)
                .distinct()
                .map(zone -> ctx.plantedZoneQuery().getByZoneName(zone).orElseThrow())
                .toList();

        String html = render("garden/list.jte", Map.of("plantedZones", plantedZones, "today", TODAY,
                "zoneTitles", titles(Set.of(TestZoneIdentifiers.Zone.Backyard.id, TestZoneIdentifiers.Zone.Box1.id))));

        assertThat(html).contains("<strong>Backyard</strong>");
        assertThat(html).contains("<strong>Box 1</strong>");
        assertThat(html).doesNotContain("<strong>" + NamedValues.value(TestZoneIdentifiers.Zone.Backyard.id) + "</strong>");
        assertThat(html).doesNotContain("<strong>" + NamedValues.value(TestZoneIdentifiers.Zone.Box1.id) + "</strong>");
        assertThat(html).contains("/garden/planted-zones/" + NamedValues.value(TestZoneIdentifiers.Zone.Backyard.id));
    }

    @Test
    void plantedZone_rendersEveryPlantingWithItsVarietyAndDates() {
        PlantedZone backyard = context().plantedZoneQuery()
                .getByZoneName(com.naturalist.zone.TestZoneIdentifiers.Zone.Backyard.id).orElseThrow();

        String html = render("garden/plantedZone.jte", Map.of("planted", backyard, "today", TODAY,
                "zoneTitles", titles(Set.of(TestZoneIdentifiers.Zone.Backyard.id))));

        assertThat(html).contains("<h1>Backyard</h1>");
        assertThat(html).contains("solanum-lycopersicum");
        assertThat(html).contains("amish-paste");
        assertThat(html).contains("2026-04-06");
        assertThat(html).contains("2026-08-10");
        // The eggplant shares the south row with the tomatoes — a mixed row, rendered as such.
        assertThat(html).contains("solanum-melongena");
        assertThat(html).contains("/garden/planted-zones/" + NamedValues.value(TestZoneIdentifiers.Zone.Backyard.id) + "/backyard-south");
    }

    /**
     * A planting whose variety was never recorded reads as "not recorded", visibly distinct from a
     * variety that exists — the same absent-is-not-a-value rule the soil console follows.
     */
    @Test
    void plantedZone_rendersAnUnrecordedVarietyAsAbsentRatherThanBlank() {
        PlantedZone box1 = context().plantedZoneQuery()
                .getByZoneName(com.naturalist.zone.TestZoneIdentifiers.Zone.Box1.id).orElseThrow();

        String html = render("garden/plantedZone.jte", Map.of("planted", box1, "today", TODAY));

        assertThat(html).contains("raphanus-sativus");
        assertThat(html).contains("not recorded");
        assertThat(html).contains("never recorded");   // the title explaining the distinction
        assertThat(html).contains("still growing");    // the basil and parsley are in
    }

    /** A row view narrows to one subdivision and says which zone it belongs to. */
    @Test
    void row_rendersOnlyThatRow() {
        PlantedZone southRow = context().plantedZoneQuery()
                .getBySubZoneName(com.naturalist.zone.TestZoneIdentifiers.Zone.Backyard.id,
                        com.naturalist.zone.subzone.SubZoneName.of("backyard-south"))
                .orElseThrow();

        String html = render("garden/plantedZone.jte", Map.of("planted", southRow, "today", TODAY));

        assertThat(html).contains("backyard-south");
        assertThat(html).contains("solanum-melongena");
        // ...and not the north row's San Marzano.
        assertThat(html).doesNotContain("san-marzano-f2");
    }

    @Test
    void notFound_namesTheKindAndTheSlug() {
        String html = render("garden/not-found.jte",
                Map.of("name", "nowhere", "back", "/garden/planted-zones"));

        assertThat(html).contains("No planted zone named <code>nowhere</code>");
        assertThat(html).contains("/garden/planted-zones");
    }
}
