package com.naturalist.identification;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorrectionLinksTest {

    private static void assertRefused(String text, String rule) {
        assertThatThrownBy(() -> CorrectionLinks.parse(text))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining(rule);
    }

    @Test
    void bareNumber_isThePage() {
        assertThat(CorrectionLinks.parse(" 985049 ").page()).isEqualTo(EolPageId.of("985049"));
    }

    @Test
    void eolUrlVariants_areThePage() {
        for (String s : List.of("https://eol.org/pages/985049", "http://www.eol.org/pages/985049/media",
                "https://eol.org/pages/985049?foo=1")) {
            assertThat(CorrectionLinks.parse(s).page()).isEqualTo(EolPageId.of("985049"));
        }
    }

    @Test
    void otherLinks_areCitations() {
        CorrectionLinks l = CorrectionLinks.parse("https://eol.org/pages/985049\nhttps://bugguide.net/node/view/7546\n"
                + "https://www.inaturalist.org/taxa/129588");
        assertThat(l.citations()).extracting(WebAddress::value).containsExactly(
                "https://bugguide.net/node/view/7546", "https://www.inaturalist.org/taxa/129588");
    }

    @Test
    void samePageTwice_isOnePage() {
        assertThat(CorrectionLinks.parse("985049\nhttps://eol.org/pages/985049").citations()).isEmpty();
    }

    @Test
    void pageLink_isTheEolDeepLink() {
        assertThat(NamedValues.value(CorrectionLinks.parse("985049").pageLink())).isEqualTo("https://eol.org/pages/985049");
    }

    @Test
    void twoPages_refused() {
        assertRefused("985049\n31072", "oneEolPage");
    }

    @Test
    void noPage_refused() {
        assertRefused("https://bugguide.net/node/view/7546", "oneEolPage");
    }

    @Test
    void otherHostPagesPath_isACitationNotAPage() {
        assertRefused("https://example.org/pages/123", "oneEolPage");
    }

    @Test
    void tenLinks_accepted() {
        assertThat(CorrectionLinks.parse(links(9)).citations()).hasSize(9);
    }

    @Test
    void elevenLinks_refused() {
        assertRefused(links(10), "atMostTenLinks");
    }

    @Test
    void notAUrl_refused() {
        assertRefused("985049\nnot-a-link", "linksAreWebAddresses");
    }

    // ----- brokenRules: the edge's check agrees with parse, rule by rule -----

    /** Text that breaks each rule alone, and text that breaks none. */
    private static final Map<String, String> BREAKS = Map.of(
            "oneEolPage", "985049\n31072",
            "atMostTenLinks", links(10),
            "linksAreWebAddresses", "985049\nnot-a-link");

    @Test
    void brokenRules_isEmptyForTextParseAccepts() {
        for (String text : List.of("985049", "https://eol.org/pages/985049\nhttps://bugguide.net/node/view/7546",
                links(9))) {
            assertThat(CorrectionLinks.brokenRules(text)).as(text).isEmpty();
            assertThat(CorrectionLinks.parse(text)).isNotNull();
        }
    }

    @Test
    void brokenRules_namesTheRuleParseRefuses_forEveryRule() {
        assertThat(BREAKS.keySet()).containsExactlyInAnyOrderElementsOf(CorrectionLinks.RULES);
        BREAKS.forEach((rule, text) -> {
            assertThat(CorrectionLinks.brokenRules(text)).as(rule).containsExactly(rule);
            assertRefused(text, rule);
        });
    }

    @Test
    void brokenRules_namesEveryBrokenRule_inRuleOrder() {
        String text = "not-a-link\n" + links(10).replace("985049\n", "");

        assertThat(CorrectionLinks.brokenRules(text))
                .containsExactly("oneEolPage", "atMostTenLinks", "linksAreWebAddresses");
    }

    @Test
    void brokenRules_neverThrows_noTextNamesNoPage() {
        assertThat(CorrectionLinks.brokenRules(null)).containsExactly("oneEolPage");
        assertThat(CorrectionLinks.brokenRules("   ")).containsExactly("oneEolPage");
    }

    /** The names of every violation the Observer finds walking {@code links}, without the observation prefix. */
    private static Set<String> violationsOf(CorrectionLinks links) {
        MethodObserver methodObserver = Observer.forClass(CorrectionLinksTest.class).forMethod("violationsOf");
        return methodObserver.observable(links, "links").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    @Test
    void directRecord_invalidWebAddress_failsInvariants() {
        CorrectionLinks links = new CorrectionLinks(EolPageId.of("985049"), List.of(WebAddress.of("not-a-link")));

        assertThat(violationsOf(links)).anyMatch(violation -> violation.endsWith("linksAreWebAddresses"));
    }

    @Test
    void directRecord_validWebAddress_holdsInvariants() {
        CorrectionLinks links = new CorrectionLinks(EolPageId.of("985049"),
                List.of(WebAddress.of("https://bugguide.net/node/view/7546")));

        assertThat(violationsOf(links)).isEmpty();
    }

    /** One EOL page and {@code citations} distinct citation links. */
    private static String links(int citations) {
        List<String> lines = new ArrayList<>();
        lines.add("985049");
        for (int n = 0; n < citations; n++) {
            lines.add("https://example.org/source/" + n);
        }
        return String.join("\n", lines);
    }
}
