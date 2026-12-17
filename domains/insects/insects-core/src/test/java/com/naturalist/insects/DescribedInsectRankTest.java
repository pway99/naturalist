package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DescribedInsectRankTest {

    private static final Observer observer = Observer.forClass(DescribedInsectRankTest.class);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery query;

    private InsectFamilyInfo apidae() {
        return query.families().getByName(TestInsectsIdentifiers.InsectFamily.Apidae.name).orElseThrow();
    }

    @Test
    void aFamilyWithFeatures_isValid() {
        MethodObserver methodObserver = observer.forMethod("aFamilyWithFeatures_isValid");

        InvariantObservation result = methodObserver.observable(
                DescribedInsectRank.of(apidae(), List.of("buzzes")), "described");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullFeatures_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullFeatures_reportsViolation");

        InvariantObservation result = methodObserver.observable(DescribedInsectRank.of(apidae(), null), "described");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".described.features");
    }
}
