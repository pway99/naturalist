package com.naturalist.authority.eol;

import com.naturalist.authority.CitationName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EolRankFactsTest {

    private static final EolPageId PAGE = EolPageId.of("985049");

    @Test
    void factsWithAValidCitation_areValid() {
        assertThat(violations("factsWithAValidCitation_areValid", "A valid fact")).isEmpty();
    }

    @Test
    void anInvalidCitation_isAViolation() {
        assertThat(violations("anInvalidCitation_isAViolation", "")).containsExactly(".facts.citations.title");
    }

    private static Iterable<String> violations(String method, String title) {
        MethodObserver methodObserver = Observer.forClass(EolRankFactsTest.class).forMethod(method);
        EolRankFacts facts = new EolRankFacts(PAGE, "Nests in grassland.",
                List.of(Eol.citation(CitationName.of("eol-fact"), PAGE, title, null, null, null)));
        return methodObserver.observable(facts, "facts").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
