package com.naturalist.library.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.library.ConceptName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LibraryLinkerTest {

    // The linker only switches on ref.name(); the domain is irrelevant here.
    private record TestDomain() implements DomainId {
        @Override
        public String value() {
            return "library";
        }
    }

    private final LibraryLinker linker = new LibraryLinker();

    @Test
    void linksConceptToConceptDetail() {
        assertThat(linker.linkFor(new EntityRef(new TestDomain(), ConceptName.of("aposematism"))))
                .isEqualTo("/concepts/aposematism");
    }

    @Test
    void returnsNullForNamesThisLinkerDoesNotOwn() {
        assertThat(linker.linkFor(new EntityRef(new TestDomain(), new ForeignName("battus-philenor")))).isNull();
    }

    @Test
    void answersNoLinkForANullRef() {
        assertThat(linker.linkFor(null)).isNull();
    }

    @Test
    void answersNoLinkForAnInvalidRef() {
        // an invalid ref is counted at WARN and answered as "no link" rather than thrown
        assertThat(linker.linkFor(new EntityRef(null, ConceptName.of("aposematism")))).isNull();
    }

    /** A name type from no library sub-context. */
    private static final class ForeignName extends EntityName {

        private ForeignName(String value) {
            super(value);
        }

        @Override
        protected int maxLength() {
            return 64;
        }
    }
}
