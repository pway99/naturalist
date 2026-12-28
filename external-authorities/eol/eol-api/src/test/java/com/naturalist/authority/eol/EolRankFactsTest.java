package com.naturalist.authority.eol;

import com.naturalist.authority.CitationName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EolRankFactsTest {

    private static final EolPageId PAGE = EolPageId.of("985049");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void missingCitations_areHeldAsNone_andCounted() {
        assertThat(new EolRankFacts(PAGE, "Nests in grassland.", null).citations()).isEmpty();
        assertThat(counts.violations("EolRankFacts.constructor.citations")).hasSize(1);
    }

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
