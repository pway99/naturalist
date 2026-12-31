package com.naturalist.clues;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolAttribution;
import com.naturalist.authority.eol.traits.EolLicence;
import com.naturalist.authority.eol.traits.EolResourceName;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.authority.eol.traits.EolTrait;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.authority.eol.traits.EolTraitValue;
import com.naturalist.ddd.WebAddress;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Whose record an answer rests on, from source texts and references nobody vetted. */
class ClueCreditsTest {

    private static final EolTraitName TRAIT = EolTraitName.fromTraitPk("R20-PK130045329");
    private static final EolResourceName GLOBI = EolResourceName.forResourceId(396);
    private static final WebAddress RECORD = WebAddress.of("https://eol.org/records/R20-PK130045329");
    private static final String INATURALIST = "http://iNaturalist.org is a place where you can record what you see in nature.";

    private static ClueCredit credit(@Nullable String source, String... references) {
        return credit(GLOBI, "Global Biotic Interactions", source, references);
    }

    private static ClueCredit credit(EolResourceName dataset, String title, @Nullable String source, String... references) {
        EolTrait trait = new EolTrait(TRAIT, EolPageId.of("1194666"), dataset,
                EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002439"),
                EolTraitValue.PageValue.of(EolPageId.of("130502")), "Argiope aurantia", source, null, null,
                null, null, null, null, null, Set.of(), Set.of(), Set.of(), List.of());
        return ClueCredits.credit(trait, new EolAttribution(TRAIT, dataset, title, "A partner",
                EolLicence.UNKNOWN, null, RECORD, List.of(references)));
    }

    /** The credit of a record Global Biotic Interactions collected, as every record here is unless it says otherwise. */
    private static ClueCredit collected(String original, @Nullable WebAddress originalLink) {
        return new ClueCredit(original, originalLink, "Global Biotic Interactions (Poelen et al., 2014)",
                WebAddress.of("https://doi.org/10.1016/j.ecoinf.2014.08.005"), RECORD);
    }

    /** What the owner of the original says is one thing, and who brought it to EOL another: both are named. */
    @Test
    void globalBioticInteractions_isTheCollector_withItsPaper() {
        ClueCredit credit = credit(INATURALIST, "https://www.inaturalist.org/observations/5");

        assertThat(credit.original()).isEqualTo("iNaturalist observation 5");
        assertThat(credit.collector()).isEqualTo("Global Biotic Interactions (Poelen et al., 2014)");
        assertThat(credit.collectorLink()).isEqualTo(WebAddress.of("https://doi.org/10.1016/j.ecoinf.2014.08.005"));
    }

    @Test
    void anyOtherDataset_isTheCollector_byItsTitleAsPlainText() {
        ClueCredit credit = credit(EolResourceName.forResourceId(1173), "Arthropod  <i>Trophic</i> Ecology Data",
                "Smith 2014.", "https://example.org/a");

        assertThat(credit).isEqualTo(new ClueCredit("Smith 2014.", WebAddress.of("https://example.org/a"),
                "Arthropod Trophic Ecology Data", null, RECORD));
    }

    @Test
    void anINaturalistObservation_isNamedAndLinked() {
        assertThat(credit(INATURALIST, "https://www.inaturalist.org/observations/123310333 "
                + "<a href='https://www.inaturalist.org/observations/123310333'>link</a>"))
                .isEqualTo(collected("iNaturalist observation 123310333",
                        WebAddress.of("https://www.inaturalist.org/observations/123310333")));
    }

    @Test
    void anINaturalistObservation_inAnyReference_isTheCredit() {
        assertThat(credit(INATURALIST, "https://example.org/first", "http://inaturalist.org/observations/5").original())
                .isEqualTo("iNaturalist observation 5");
    }

    @Test
    void hosts_isItsCitation_linkedToItsDoi() {
        String citation = "Gaden S. Robinson; Phillip R. Ackery (2023). HOSTS. Natural History Museum.";

        assertThat(credit(citation, "doi:10.5519/qd.bsucrxdz 10.5519/qd.bsucrxdz"))
                .isEqualTo(collected(citation, WebAddress.of("https://doi.org/10.5519/qd.bsucrxdz")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            See https://example.org/a?b=1. | https://example.org/a?b=1
            (https://example.org/a), then https://example.org/b | https://example.org/a
            <https://example.org/a> | https://example.org/a
            https://doi.org/10.5519/qd.bsucrxdz | https://doi.org/10.5519/qd.bsucrxdz
            DOI: 10.1000/ab.cd; https://example.org/a | https://doi.org/10.1000/ab.cd
            https://?x https://example.org/a | https://example.org/a
            https://example.org/a<br/>Accessed 2020 | https://example.org/a
            https://example.org/a<a href='https://example.org/b'>link</a> | https://example.org/a
            10.1000/ab<i>c</i> | https://doi.org/10.1000/ab
            (see 10.1000/ab(c)d). | https://doi.org/10.1000/ab(c)d
            See 10.1016/S0022-0981(03). | https://doi.org/10.1016/S0022-0981(03)
            [https://example.org/a(b)], | https://example.org/a(b)
            """)
    void linksToTheFirstValidAddressOrDoi(String reference, String link) {
        assertThat(credit("A dataset", reference).originalLink()).isEqualTo(WebAddress.of(link));
    }

    /** 6.5% of the 2026 import's references hold their address in the anchor alone. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            Field Museum of Natural History (Zoology) Insect, Arachnid and Myriapod Collection - Version 12.56. Accessed at on 26 Dec 2023. <a href='https://db.fieldmuseum.org/583aa68b-517f-4909-aa2c-f64674da96d5'>link</a> | https://db.fieldmuseum.org/583aa68b-517f-4909-aa2c-f64674da96d5
            Castaño, J. H. 2009. Murciélagos frugívoros. Mérida, Venezuela. <a href='https://batbase.org/interaction/14282'>link</a> | https://batbase.org/interaction/14282
            A paper. <a class="x" href="https://example.org/a">link</a> | https://example.org/a
            A paper. <a href='javascript:alert(1)'>link</a> <a href='https://example.org/b'>link</a> | https://example.org/b
            <a href='https://example.org/in-the-anchor'>link</a> See https://example.org/visible | https://example.org/visible
            <a href='https://example.org/in-the-anchor'>link</a> doi:10.1000/ab | https://doi.org/10.1000/ab
            """)
    void linksToTheAnchorsAddress_whenTheTextShowsNone(String reference, String link) {
        assertThat(credit("A dataset", reference).originalLink()).isEqualTo(WebAddress.of(link));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<script>alert(1)</script>",
            "<script src='https://evil.example/x.js'></script>",
            "javascript:alert(1)",
            "<a href='javascript:alert(1)'>link</a>",
            "<a href='ftp://example.org/a'>link</a>",
            "<a data-href='https://example.org/a'>link</a>",
            "<a title='https://example.org/a'>link</a>",
            "<img href='https://example.org/a'>",
            "ftp://example.org/a",
            "data:text/html,hello",
            "Smith 2014, pages 10.5 to 11",
            " "
    })
    void aReferenceWithNoSafeAddress_hasNoLink(String reference) {
        assertThat(credit("A dataset", reference)).isEqualTo(collected("A dataset", null));
    }

    @Test
    void noReference_isTheSourceTextAlone() {
        assertThat(credit("A dataset")).isEqualTo(collected("A dataset", null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            <i>Battus philenor</i> on <b>plants</b> | Battus philenor on plants
            Smith 2014.<script>alert(1)</script> | Smith 2014.alert(1)
            Body length < 5 mm and > 2 mm | Body length < 5 mm and > 2 mm
            Two    words | Two words
            Castaño 2009. Mérida. <a href='https://batbase.org/interaction/14282'>link</a> | Castaño 2009. Mérida.
            Castaño 2009, a <a href='https://example.org'>link in the chain</a> | Castaño 2009, a link in the chain
            Smith 2014. Data. Accessed at <https://example.org/x> on 07 Oct 2022. | Smith 2014. Data.
            Smith 2014. <a href='https://example.org' | Smith 2014.
            """)
    void theSourceText_isPlain(String source, String original) {
        assertThat(credit(source).original()).isEqualTo(original);
    }

    /** What is stripped leaves no tag behind, and makes none of what was around it. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            <<b>script>alert(1)<<b>/script> | script>alert(1)/script>
            <<<b><b>script>alert(1) | script>alert(1)
            Seen <<b>!-- here | Seen !-- here
            <https://x onclick=alert(1)>hi | hi
            Smith 2014 <https://example.org/x> | Smith 2014 <https://example.org/x>
            Smith 2014 <<b>https://x onclick=alert(1)>hi | Smith 2014 https://x onclick=alert(1)>hi
            """)
    void noTagSurvivesTheStripping(String source, String original) {
        assertThat(credit(source).original()).isEqualTo(original);
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "<br/>", "Accessed at https://example.org on 07 Oct 2022."})
    void aSourceWithNothingToSay_isCreditedToItsDataset(String source) {
        assertThat(credit(source).original()).isEqualTo("Global Biotic Interactions");
    }

    @Test
    void noSource_isCreditedToItsDataset() {
        assertThat(credit(null).original()).isEqualTo("Global Biotic Interactions");
    }

    /**
     * Text of any length and shape is read in time that grows with its length alone. Each shape has the limit to itself:
     * read once it takes a fraction of a second, and read again from every character it takes far longer than the limit.
     * It runs in a thread of its own, because a pattern at work cannot be interrupted.
     */
    @ParameterizedTest
    @ValueSource(strings = {"<", "<<b>", "<https://", "<a ", "<a href='", "<a>link", " href='https://a", "https://",
            "10.1234", "10.1234/a", ".", ")", "(", "https://a)", " "})
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void hostileText_isReadQuickly(String part) {
        String hostile = part.repeat(200_000);

        assertThat(credit(hostile, hostile).record()).isEqualTo(RECORD);
        assertThat(credit("a" + hostile + "b", "https://a" + hostile + "b").record()).isEqualTo(RECORD);
    }
}
