package com.naturalist.taxonomy;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.FeatureViewAssemblerTest.Rank;
import com.naturalist.taxonomy.OrganismFeatureView.RankGroup;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrganismFeatureViewTest {

    private static final Rank GENUS = new Rank("battus");

    @Test
    void aViewOfValidGroups_isValid() {
        assertThat(violations("aViewOfValidGroups_isValid", new RankGroup<>(GENUS, List.of("Blue sheen")))).isEmpty();
    }

    @Test
    void anInvalidGroup_isAViolation() {
        assertThat(violations("anInvalidGroup_isAViolation", new RankGroup<>(new Rank("Not A Slug"), null)))
                .containsExactlyInAnyOrder(".view.groups.[0].rank", ".view.groups.[0].features");
    }

    private static Iterable<String> violations(String method, RankGroup<Rank, String> group) {
        MethodObserver methodObserver = Observer.forClass(OrganismFeatureViewTest.class).forMethod(method);
        return methodObserver.observable(new OrganismFeatureView<>(GENUS, List.of(group)), "view")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
