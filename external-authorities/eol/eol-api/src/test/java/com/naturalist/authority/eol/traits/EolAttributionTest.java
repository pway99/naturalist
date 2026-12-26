package com.naturalist.authority.eol.traits;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class EolAttributionTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final Observer observer = Observer.forClass(EolAttributionTest.class);
    private static final EolPageId APIS = EolPageId.of("1045608");
    private static final EolPageId INSECTA = EolPageId.of("344");
    private static final EolTermUri PRESENT = EolTermUri.of("http://eol.org/schema/terms/Present");
    private static final EolTermUri LOCALITY = EolTermUri.of("http://rs.tdwg.org/dwc/terms/locality");
    private static final EolMetadataName FIRST_REFERENCE = EolMetadataName.of("reference-13915381");
    private static final EolMetadataName SECOND_REFERENCE = EolMetadataName.of("reference-13915382");
    private static final EolMetadataName LOCALITY_NOTE = EolMetadataName.of("occurrencemetadatum-1");

    private static EolTrait trait(String traitPk, EolPageId page, String source, List<EolMetadataName> metadata) {
        return new EolTrait(EolTraitName.fromTraitPk(traitPk), page, EolResourceName.forResourceId(54), PRESENT,
                EolTraitValue.TermValue.of(EolTermUri.of("http://www.geonames.org/2017370")), "Apis mellifera", source,
                null, null, null, null, null, null, null, Set.of(), Set.of(), Set.of(), metadata);
    }

    private static EolResource resource(EolLicence licence, EolLicence.Origin origin) {
        return new EolResource(EolResourceName.forResourceId(54), 54, "North Pacific Species List",
                "Water Body Checklists", null, null, 101, "13319947", licence, origin);
    }

    private static Map<EolMetadataName, EolTraitMetadata> metadata() {
        return Map.of(
                FIRST_REFERENCE, new EolTraitMetadata(FIRST_REFERENCE, EolAttribution.REFERENCE,
                        EolTraitValue.Literal.of("FreshData. Accessed November 2017")),
                SECOND_REFERENCE, new EolTraitMetadata(SECOND_REFERENCE, EolAttribution.REFERENCE,
                        EolTraitValue.Literal.of("GeoNames, http://www.geonames.org/, Accessed Feb 2017")),
                LOCALITY_NOTE, new EolTraitMetadata(LOCALITY_NOTE, LOCALITY, EolTraitValue.Literal.of("Hawaii")));
    }

    private static String violations(String method, ReadModel model) {
        return observer.forMethod(method).observable(model, "model").violations().stream()
                .map(Constraint::name).collect(Collectors.joining(","));
    }

    @Test
    void licence_ccBy_labelAndDeed() {
        assertThat(EolLicence.CC_BY_4_0.label()).isEqualTo("CC BY 4.0");
        assertThat(EolLicence.CC_BY_4_0.deed()).isEqualTo(WebAddress.of("https://creativecommons.org/licenses/by/4.0/"));
        assertThat(EolLicence.CC0_1_0.deed()).isEqualTo(WebAddress.of("https://creativecommons.org/publicdomain/zero/1.0/"));
    }

    @Test
    void licence_unknown_labelSaysNotStated() {
        assertThat(EolLicence.UNKNOWN.label()).isEqualTo("licence not stated by EOL");
        assertThat(EolLicence.UNKNOWN.deed()).isNull();
    }

    @Test
    void licence_other_labelIsId() {
        EolLicence other = EolLicence.of("cc-by-nd-4.0");

        assertThat(other.label()).isEqualTo("cc-by-nd-4.0");
        assertThat(other.deed()).isNull();
    }

    @Test
    void attribution_carriesBothReferencesInRecordOrder_andNothingElse() {
        EolTrait trait = trait("R101-PK131217610", APIS, "https://www.gbif.org/occurrence/map?taxon_key=1341976",
                List.of(SECOND_REFERENCE, LOCALITY_NOTE, FIRST_REFERENCE));

        EolAttribution attribution = EolAttribution.of(trait, resource(EolLicence.CC_BY_4_0, EolLicence.Origin.ZENODO),
                metadata());

        assertThat(attribution.references()).containsExactly(
                "GeoNames, http://www.geonames.org/, Accessed Feb 2017", "FreshData. Accessed November 2017");
        assertThat(attribution.resourceTitle()).isEqualTo("North Pacific Species List");
        assertThat(attribution.partner()).isEqualTo("Water Body Checklists");
        assertThat(attribution.licence()).isEqualTo(EolLicence.CC_BY_4_0);
        assertThat(attribution.source()).isEqualTo(WebAddress.of("https://www.gbif.org/occurrence/map?taxon_key=1341976"));
        assertThat(violations("attribution_valid", attribution)).isEmpty();
    }

    @Test
    void attribution_sourceNotAUrl_hasNoSourceLink() {
        EolTrait trait = trait("R101-PK131217610", APIS, "Smith 1998, field notes", List.of());

        EolAttribution attribution = EolAttribution.of(trait, resource(EolLicence.CC0_1_0, EolLicence.Origin.ZENODO),
                Map.of());

        assertThat(attribution.source()).isNull();
        assertThat(attribution.references()).isEmpty();
        assertThat(violations("attribution_noSource", attribution)).isEmpty();
    }

    @Test
    void attribution_ofARecordWithNoValue_isStillMade() {
        EolTrait trait = new EolTrait(EolTraitName.fromTraitPk("R101-PK131217610"), APIS,
                EolResourceName.forResourceId(54), PRESENT, null, null, null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), Set.of(), List.of());

        EolAttribution attribution = EolAttribution.of(trait, resource(EolLicence.CC0_1_0, EolLicence.Origin.ZENODO),
                Map.of());

        assertThat(violations("attribution_noValue", attribution)).isEmpty();
    }

    @Test
    void attribution_recordLink_usesTraitPk() {
        EolAttribution eolPk = EolAttribution.of(trait("R101-PK131217610", APIS, null, List.of()),
                resource(EolLicence.UNKNOWN, EolLicence.Origin.NONE), Map.of());
        EolAttribution hexPk = EolAttribution.of(trait("07c1fd53bbb7eb438c61080213d7dda5", APIS, null, List.of()),
                resource(EolLicence.UNKNOWN, EolLicence.Origin.NONE), Map.of());

        assertThat(eolPk.record()).isEqualTo(WebAddress.of("https://eol.org/records/R101-PK131217610"));
        assertThat(hexPk.record()).isEqualTo(WebAddress.of("https://eol.org/records/07c1fd53bbb7eb438c61080213d7dda5"));
        assertThat(eolPk.licence().label()).isEqualTo("licence not stated by EOL");
    }

    @Test
    void citation_isOnlineSourcePointingAtRecord() {
        EolAttribution attribution = EolAttribution.of(trait("R101-PK131217610", APIS, null, List.of()),
                resource(EolLicence.CC_BY_4_0, EolLicence.Origin.ZENODO), Map.of());

        OnlineSource citation = attribution.citation();

        assertThat(NamedValues.value(citation.name())).isEqualTo("eol-record-r101-pk131217610");
        assertThat(citation.authorityReference().source()).isEqualTo(Eol.SOURCE);
        assertThat(citation.authorityReference().url()).isEqualTo(attribution.record());
        assertThat(citation.title()).isEqualTo("North Pacific Species List (EOL TraitBank record R101-PK131217610)");
        assertThat(citation.author()).isEqualTo("Water Body Checklists");
        assertThat(observer.forMethod("citation_isOnlineSourcePointingAtRecord").namedEntity(citation, "citation").violations()).isEmpty();
    }

    @Test
    void pageTraits_inheritedEntry_valid() {
        EolTrait inherited = trait("R101-PK131217610", INSECTA, null, List.of());
        EolPageTraits view = view(inherited, INSECTA);

        assertThat(violations("pageTraits_valid", view)).isEmpty();
    }

    @Test
    void pageTraits_entryInheritedFromMustMatchTraitPage_violates() {
        EolTrait inherited = trait("R101-PK131217610", INSECTA, null, List.of());

        assertThat(violations("pageTraits_noInheritedFrom", view(inherited, null)))
                .contains("inheritedFromMatchesRecordPage");
        assertThat(violations("pageTraits_ownMarkedInherited", view(trait("R101-PK131217610", APIS, null, List.of()), INSECTA)))
                .contains("inheritedFromMatchesRecordPage");
    }

    @Test
    void pageTraits_moreThanFirstPerGroup_violates() {
        List<EolPageTraits.Entry> entries = new ArrayList<>();
        for (int n = 1; n <= EolPageTraits.FIRST_PER_GROUP + 1; n++) {
            EolTrait trait = trait("R101-PK" + n, APIS, null, List.of());
            entries.add(new EolPageTraits.Entry(trait, null, EolAttribution.of(trait,
                    resource(EolLicence.CC_BY_4_0, EolLicence.Origin.ZENODO), Map.of())));
        }
        EolPageTraits view = new EolPageTraits(APIS, List.of(new EolPageTraits.Group(present(), 6, 0, entries)), Map.of());

        assertThat(violations("pageTraits_tooMany", view)).contains("first");
    }

    @Test
    void pageTraits_groupWithNoRecords_violates() {
        EolPageTraits view = new EolPageTraits(APIS, List.of(new EolPageTraits.Group(present(), 0, 0, List.of())), Map.of());

        assertThat(violations("pageTraits_emptyGroup", view)).contains("hasRecords");
    }

    @Test
    void pageTraits_aTermUnderAMalformedUri_violates() {
        EolPageTraits view = new EolPageTraits(APIS, List.of(), Map.of(EolTermUri.of("not a uri"), present()));

        assertThat(violations("pageTraits_malformedTermUri", view).split(",")).hasSize(2)
                .anyMatch(name -> name.endsWith("model.terms.uri"))
                .anyMatch(name -> name.endsWith("model.termsKeyedByTheirUri"));
    }

    private static EolTerm present() {
        return new EolTerm(EolTermName.forUri(PRESENT), PRESENT, "geographic distribution", EolTerm.Kind.MEASUREMENT,
                Set.of());
    }

    private static EolPageTraits view(EolTrait trait, EolPageId inheritedFrom) {
        EolPageTraits.Entry entry = new EolPageTraits.Entry(trait, inheritedFrom, EolAttribution.of(trait,
                resource(EolLicence.CC_BY_4_0, EolLicence.Origin.ZENODO), Map.of()));
        return new EolPageTraits(APIS, List.of(new EolPageTraits.Group(present(), 0, 1, List.of(entry))), Map.of());
    }

    @Test
    void attribution_aBadReference_isCountedAndLeftOut_andTheOthersAreListed() {
        EolTrait trait = trait("R101-PK131217610", APIS, null, List.of(FIRST_REFERENCE, SECOND_REFERENCE));
        Map<EolMetadataName, EolTraitMetadata> metadata = Map.of(
                FIRST_REFERENCE, new EolTraitMetadata(FIRST_REFERENCE, EolAttribution.REFERENCE, null),
                SECOND_REFERENCE, metadata().get(SECOND_REFERENCE));

        EolAttribution attribution = EolAttribution.of(trait, resource(EolLicence.CC_BY_4_0, EolLicence.Origin.ZENODO),
                metadata);

        assertThat(attribution.references()).containsExactly("GeoNames, http://www.geonames.org/, Accessed Feb 2017");
        assertThat(counts.violationsUnder("EolAttribution.of.metadata.value")).isNotEmpty();
    }
}
