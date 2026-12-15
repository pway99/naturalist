package com.naturalist.soil;

import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.SearchResults;
import com.naturalist.chemistry.element.ElementName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.garden.CropTypeName;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.library.GlossaryLinker;
import com.naturalist.soil.catalog.NutrientChemistryLinks;
import com.naturalist.soil.observation.LabAnalysis;
import com.naturalist.soil.observation.LabAnalysisId;
import com.naturalist.soil.observation.LabAnalysisInfo;
import com.naturalist.soil.observation.MeasurementUnit;
import com.naturalist.soil.observation.MicroNutrients;
import com.naturalist.soil.observation.NutrientPanel;
import com.naturalist.soil.observation.NutrientReading;
import com.naturalist.soil.observation.NutrientReadingId;
import com.naturalist.soil.observation.Nutrients;
import com.naturalist.soil.observation.PrimaryNutrients;
import com.naturalist.soil.observation.ReportedOptimumCollection;
import com.naturalist.soil.observation.ReportedRecommendationCollection;
import com.naturalist.soil.observation.SecondaryNutrients;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneTestContext;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class SoilConsoleTemplateTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private SoilTestContext context() {
        return SoilTestContext.create(nte);
    }

    /** The titles the controller looks up in one read: the fixture zones' own. */
    private Map<ZoneId, String> titles() {
        return ZoneTestContext.create(nte).zoneQuery().info()
                .findByNameSet(Set.of(TestZoneIdentifiers.Zone.Box1.id, TestZoneIdentifiers.Zone.Backyard.id)).stream()
                .collect(Collectors.toMap(ZoneInfo::id, info -> NamedValues.value(info.name())));
    }

    @Test
    void list_rendersProfilesWithZoneAndCrop() {
        SoilTestContext ctx = context();
        List<SoilProfile> profiles = ctx.soilProfileInfoQuery()
                .findPage(PageRequest.console(0)).content().stream()
                .map(info -> ctx.soilProfileQuery().getBySoilProfileName(info.name()).orElseThrow())
                .toList();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("soil/list.jte", Map.of("profiles", profiles, "zoneTitles", titles()), output);

        String html = output.toString();
        assertThat(html).contains("box1");
        assertThat(html).contains("<dd>Box 1");
        assertThat(html).doesNotContain("<dd>box-1");
        assertThat(html).contains("tomato");
        assertThat(html).contains("/soil/profiles/box1");
    }

    @Test
    void profile_rendersPanelAndCharacteristics() {
        SoilProfile box1 = SoilTestContext.create(nte).soilProfileQuery()
                .getBySoilProfileName(SoilProfileName.of("box1")).orElseThrow();
        GlossaryLinker glossaryLinker = GlossaryLinker.of(LibraryTestContext.create(nte).glossaryTermQuery()
                .findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE)).content());
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("soil/profile.jte",
                Map.of("profile", box1, "glossaryLinker", glossaryLinker, "zoneTitles", titles()), output);

        String html = output.toString();
        assertThat(html).contains("<dd>Box 1");
        assertThat(html).doesNotContain("<dd>box-1");
        assertThat(html).contains("Nitrate-N");
        assertThat(html).contains("6.99");           // soluble calcium
        assertThat(html).contains("lbs/1000 ft²");    // MeasurementUnit.symbol()
        assertThat(html).contains("7.2");             // pH
        assertThat(html).contains("44.9");            // CEC
        assertThat(html).contains("SAR (sodium adsorption ratio)");
        // The optimum the lab printed, in the lab's own notation, beside each value.
        assertThat(html).contains("5.3 - 7.2");
        assertThat(html).contains("&lt; 19");           // soluble sodium's ceiling, no invented floor
        // Any verdict on the page says whose it is.
        assertThat(html).contains("our comparison against the lab's printed range");
        // Position carries a colour class per verdict, so the three read apart at a glance.
        assertThat(html).contains("verdict verdict-below");    // nitrate-N 1.36 against 5.3 - 7.2
        assertThat(html).contains("verdict verdict-within");
        assertThat(html).contains("verdict verdict-above");    // zinc 6.35 against 0.39 - 4.0
        assertThat(html).contains("as printed by the lab");
        // ...and never claims a band or a position within one.
        assertThat(html).doesNotContain("Moderately");
        assertThat(html).doesNotContain("Very Low");
        // Hydrogen was below the lab's detection limit — shown as a bound, and the sum as a range.
        assertThat(html).contains("&lt; 1.00");
        assertThat(html).contains("hydrogen was below the detection limit");
    }

    /**
     * The lab's advice renders with "apply none" distinguishable from a row that is simply
     * missing, and the censored gypsum requirement as a bound rather than a measurement.
     */
    @Test
    void profile_rendersRecommendationsWithNoneDistinctFromAbsent() {
        SoilProfile box1 = SoilTestContext.create(nte).soilProfileQuery()
                .getBySoilProfileName(SoilProfileName.of("box1")).orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("soil/profile.jte",
                Map.of("profile", box1, "glossaryLinker", GlossaryLinker.none()), output);

        String html = output.toString();
        assertThat(html).contains("What the lab recommended");
        assertThat(html).contains("11.2");                       // potassium, an actual application
        assertThat(html).doesNotContain("advised-none"); // "apply none" is advice, styled as such
        assertThat(html).doesNotContain("recommended applying none");
        assertThat(html).contains("&lt; 0.50");                  // the censored gypsum requirement
        assertThat(html).contains("tons/AF");
    }

    @Test
    void profile_linksGlossaryTermsWithDefinitionPopovers() {
        SoilProfile box1 = SoilTestContext.create(nte).soilProfileQuery()
                .getBySoilProfileName(SoilProfileName.of("box1")).orElseThrow();
        GlossaryLinker glossaryLinker = GlossaryLinker.of(LibraryTestContext.create(nte).glossaryTermQuery()
                .findPage(PageRequest.first(PageRequest.MAX_PAGE_SIZE)).content());
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("soil/profile.jte",
                Map.of("profile", box1, "glossaryLinker", glossaryLinker), output);

        String html = output.toString();
        // Physical labels become definition popovers linking back to /glossary.
        assertThat(html).contains("class=\"glossary-link\"");
        assertThat(html).contains(">CEC</button>");
        assertThat(html).contains("/glossary/cec");
        assertThat(html).contains("/glossary/ec");
        // The one-time fraction legend links exchangeable and soluble once each.
        assertThat(html).contains(">exchangeable</button>");
        assertThat(html).contains(">soluble</button>");
    }

    @Test
    void profile_linksNutrientLabelsToTheirSubstance() {
        SoilProfile box1 = SoilTestContext.create(nte).soilProfileQuery()
                .getBySoilProfileName(SoilProfileName.of("box1")).orElseThrow();
        // A catalog that owns the element slugs, and a linker that routes them —
        // the same answers the assembled app gives.
        NutrientChemistryLinks links = NutrientChemistryLinks.of(
                new StubElementCatalog(Set.of("calcium", "phosphorus", "boron")),
                ref -> ref.name() instanceof ElementName n
                        ? "/chemistry/elements/" + NamedValues.value(n) : null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("soil/profile.jte",
                Map.of("profile", box1, "glossaryLinker", GlossaryLinker.none(),
                        "chemistryLinks", links), output);

        String html = output.toString();
        assertThat(html).contains("href=\"/chemistry/elements/calcium\"");
        assertThat(html).contains("href=\"/chemistry/elements/phosphorus\"");
        assertThat(html).contains("reported as an oxide equivalent");
        // Not catalogued in this stub: zinc stays plain text.
        assertThat(html).doesNotContain("/chemistry/elements/zinc");
        assertThat(html).contains("Zinc");
    }

    @Test
    void profile_rendersWithoutLinksWhenNoResolverIsSupplied() {
        SoilProfile box1 = SoilTestContext.create(nte).soilProfileQuery()
                .getBySoilProfileName(SoilProfileName.of("box1")).orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("soil/profile.jte",
                Map.of("profile", box1, "glossaryLinker", GlossaryLinker.none()), output);

        String html = output.toString();
        assertThat(html).doesNotContain("/chemistry/elements/");
        assertThat(html).contains("Calcium (Sol)");
    }

    /**
     * A nutrient the lab never reported must not read as a measurement. The panel below carries a
     * genuine zero for nitrate-N and nothing at all for every other row; the page has to say those
     * are different, or a reader will treat an unrun test as a depleted soil.
     */
    @Test
    void profile_rendersUnreportedNutrientDistinctlyFromReportedZero() {
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("soil/profile.jte",
                Map.of("profile", shortPanelProfile(), "glossaryLinker", GlossaryLinker.none()), output);

        String html = output.toString();
        assertThat(html).contains("0.00");            // nitrate-N really was measured at zero
        assertThat(html).contains("not reported");    // ...every other row was not measured at all
        assertThat(html).contains("Phosphorus");      // the absent row keeps its label
        // No physical row on this analysis either — stated, not crashed on.
        assertThat(html).contains("No physical or derived measurements on record");
        assertThat(html).doesNotContain("meq/100g");
    }

    /** Synthetic — a structural fixture, not garden chemistry. */
    private static SoilProfile shortPanelProfile() {
        LabAnalysisId id = LabAnalysisId.create();
        NutrientPanel panel = new NutrientPanel(
                new PrimaryNutrients(
                        Optional.of(new NutrientReading(NutrientReadingId.create(), Nutrients.NITRATE_N,
                                id, new BigDecimal("0.00"), MeasurementUnit.LBS_PER_1000_SQFT)),
                        Optional.empty(), Optional.empty(), Optional.empty()),
                new SecondaryNutrients(Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()),
                new MicroNutrients(Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty(), Optional.empty()));
        LabAnalysisInfo info = new LabAnalysisInfo(id, SoilProfileName.of("box1"), CropTypeName.of("lettuce"),
                LocalDate.of(2026, 8, 17), "SYNTHETIC LAB", "XX 0000000-000", null, null, null);
        return new SoilProfile(
                new SoilProfileInfo(SoilProfileName.of("box1"), TestZoneIdentifiers.Zone.Box1.id, null),
                List.of(new LabAnalysis(info, panel, Optional.empty(),
                        ReportedOptimumCollection.empty(), ReportedRecommendationCollection.empty())));
    }

    private record StubElementCatalog(Set<String> knownSlugs) implements Catalog {
        @Override
        public SearchResults search(String text) {
            return SearchResults.empty();
        }

        @Override
        public Set<DomainId> domainsReferencing(Class<? extends EntityName> referenceType) {
            return Set.of();
        }

        @Override
        public Map<DomainId, List<EntityRef>> findReferencesTo(EntityName target) {
            return Map.of();
        }

        @Override
        public Optional<EntityRef> findBySlug(String slug) {
            return knownSlugs.contains(slug)
                    ? Optional.of(new EntityRef(new ChemistryStubDomain(), ElementName.of(slug)))
                    : Optional.empty();
        }
    }

    private record ChemistryStubDomain() implements DomainId {
        @Override
        public String value() {
            return "chemistry";
        }
    }
}
