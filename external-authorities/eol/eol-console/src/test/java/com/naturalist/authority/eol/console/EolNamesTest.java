package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class EolNamesTest {

    private static final Observer observer = Observer.forClass(EolNamesTest.class);

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void label_ofNoTerm_isEmpty_andNoFailure() {
        assertThat(EolNames.empty().label(null)).isEmpty();
        assertThat(counts.violations("EolNames.label.uri")).isEmpty();
    }

    @Test
    void label_ofAMalformedTerm_isEmpty_andCounted() {
        assertThat(EolNames.empty().label(EolTermUri.of("not a uri"))).isEmpty();
        assertThat(counts.violations("EolNames.label.uri")).hasSize(1);
    }

    @Test
    void missingMaps_areHeldAsEmpty_andCounted() {
        EolNames names = EolNames.of(null, null);

        assertThat(names.terms()).isEmpty();
        assertThat(names.pages()).isEmpty();
        assertThat(counts.violations("EolNames.constructor.terms")).hasSize(1);
        assertThat(counts.violations("EolNames.constructor.pages")).hasSize(1);
    }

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
