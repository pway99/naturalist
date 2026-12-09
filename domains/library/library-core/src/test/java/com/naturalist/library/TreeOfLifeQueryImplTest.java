package com.naturalist.library;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TreeOfLifeQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    TreeOfLifeQuery query;

    @Test
    void getByName_knownName_returnsTheView() {
        Optional<CladeView> result = query.getByName(CladeName.of("holometabola"));

        assertThat(result).isPresent();
        assertThat(result.get().subject().name()).isEqualTo(CladeName.of("holometabola"));
    }

    @Test
    void getByName_unknownName_returnsEmpty() {
        assertThat(query.getByName(CladeName.of("unobtainium"))).isEmpty();
    }

    @Test
    void getByName_rejectsNull() {
        assertThatThrownBy(() -> query.getByName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void getByName_rejectsAMalformedName() {
        assertThatThrownBy(() -> query.getByName(CladeName.of("Not A Slug")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void ancestry_endsWithTheSubject() {
        List<CladeStep> ancestry = query.ancestry(CladeName.of("insecta"));

        assertThat(ancestry.stream().map(step -> NamedValues.value(step.name())).toList())
                .containsExactly("eukaryota", "animalia", "arthropoda", "insecta");
    }

    @Test
    void ancestry_unknownName_isEmpty() {
        assertThat(query.ancestry(CladeName.of("unobtainium"))).isEmpty();
    }

    @Test
    void ancestry_rejectsNull() {
        assertThatThrownBy(() -> query.ancestry(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void tree_isRootedAtEukaryota() {
        assertThat(query.tree().name()).isEqualTo(CladeName.of("eukaryota"));
    }
}
