package com.naturalist.catalog;

import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppLinksTest {

    private record Domain(String value) implements DomainId {
    }

    private static final class Slug extends EntityName {
        private Slug(String value) {
            super(value);
        }

        @Override
        protected int maxLength() {
            return 96;
        }
    }

    private static final EntityRef IN_THE_APP = ref("battus-philenor");
    private static final EntityRef CONSOLE_ONLY = ref("apis-mellifera");
    private static final EntityRef NOWHERE = ref("aesculus-californica");

    private static final EntityRefLinker CONSOLE = ref -> ref.equals(NOWHERE) ? null : "/insects/" + ref.displayLabel();
    private static final AppRefLinker NO_PAGES = ref -> null;
    private static final AppRefLinker APP = ref -> ref.equals(IN_THE_APP) ? "/app/insects/battus-philenor" : null;

    private final AppLinks links = new AppLinks(CONSOLE, List.of(NO_PAGES, APP));

    @Test
    void linkFor_anEntryTheAppHas_isTheAppsPage() {
        assertThat(links.linkFor(IN_THE_APP)).isEqualTo("/app/insects/battus-philenor");
    }

    @Test
    void linkFor_anEntryTheAppLacks_isTheConsolesPage() {
        assertThat(links.linkFor(CONSOLE_ONLY)).isEqualTo("/insects/apis-mellifera");
        assertThat(new AppLinks(CONSOLE, List.of()).linkFor(IN_THE_APP)).isEqualTo("/insects/battus-philenor");
    }

    @Test
    void linkFor_anEntryWithNoPage_isNull() {
        assertThat(links.linkFor(NOWHERE)).isNull();
    }

    @Test
    void linkFor_aMissingOrBrokenRef_isNull() {
        assertThat(links.linkFor(null)).isNull();
        assertThat(links.linkFor(new EntityRef(null, new Slug("battus-philenor")))).isNull();
    }

    @Test
    void constructor_refusesMissingLinkers() {
        assertThatThrownBy(() -> new AppLinks(null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("console")
                .hasMessageContaining("app");
    }

    private static EntityRef ref(String slug) {
        return new EntityRef(new Domain("insects"), new Slug(slug));
    }
}
