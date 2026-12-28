package com.naturalist.authority;

import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuthorityContentTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final AuthorityReference REFERENCE = new AuthorityReference(
            new AuthoritySource("eol", "Encyclopedia of Life"), WebAddress.of("https://eol.org/pages/1188585"));

    @Test
    void contentWithAValidCitation_isValid() {
        assertThat(violations("contentWithAValidCitation_isValid", "Battus philenor")).isEmpty();
    }

    @Test
    void anInvalidCitation_isAViolation() {
        assertThat(violations("anInvalidCitation_isAViolation", "")).containsExactly(".content.citations.title");
    }

    private static Iterable<String> violations(String method, String title) {
        MethodObserver methodObserver = Observer.forClass(AuthorityContentTest.class).forMethod(method);
        AuthorityContent content = new AuthorityContent(REFERENCE, "Lives on pipevine.",
                List.of(new OnlineSource(CitationName.of("eol-fact"), REFERENCE, title, null, null, null)));
        return methodObserver.observable(content, "content")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    @Test
    void missingCitations_areHeldAsNone_andCounted() {
        assertThat(new AuthorityContent(REFERENCE, "Lives on pipevine.", null).citations()).isEmpty();
        assertThat(counts.violations("AuthorityContent.constructor.citations")).hasSize(1);
    }
}
