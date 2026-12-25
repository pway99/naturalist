package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class EolNamesTest {

    private static final Observer observer = Observer.forClass(EolNamesTest.class);

    @Test
    void noNames_areValid() {
        MethodObserver methodObserver = observer.forMethod("noNames_areValid");

        assertThat(methodObserver.observable(EolNames.empty(), "names").violations()).isEmpty();
    }

    @Test
    void aMalformedKeyAndAMissingValue_areViolations() {
        MethodObserver methodObserver = observer.forMethod("aMalformedKeyAndAMissingValue_areViolations");
        EolNames names = EolNames.of(Collections.singletonMap(EolTermUri.of("not a uri"), null),
                Collections.singletonMap(EolPageId.of(""), null));

        assertThat(methodObserver.observable(names, "names")
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".names.terms.uri", ".names.terms.term", ".names.pages.page", ".names.pages.taxon");
    }
}
