package com.naturalist.authority.eol;

import com.naturalist.ddd.WebAddress;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EolTest {

    @Test
    void pageIdOf_aDeepLink_isItsPageId() {
        EolPageId apis = EolPageId.of("1045608");

        assertThat(Eol.pageIdOf(Eol.deepLink(apis))).contains(apis);
        assertThat(Eol.pageIdOf(WebAddress.of("https://eol.org/pages/1045608/"))).contains(apis);
    }

    @Test
    void pageIdOf_anotherHost_isEmpty() {
        assertThat(Eol.pageIdOf(WebAddress.of("https://example.org/pages/1045608"))).isEmpty();
        assertThat(Eol.pageIdOf(WebAddress.of("https://eol.org/resources/452"))).isEmpty();
    }

    @Test
    void pageIdOf_aNonNumericId_isEmpty() {
        assertThat(Eol.pageIdOf(WebAddress.of("https://eol.org/pages/apis-mellifera"))).isEmpty();
    }

    @Test
    void pageIdOf_noAddress_isEmpty() {
        assertThat(Eol.pageIdOf(null)).isEmpty();
    }
}
