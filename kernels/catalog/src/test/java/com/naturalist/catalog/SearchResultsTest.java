package com.naturalist.catalog;

import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchResultsTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final SearchResults TWO = SearchResults.of(List.of(
            hit("borage", MatchKind.EXACT_SLUG), hit("borago", MatchKind.PREFIX)));

    private record Plants() implements DomainId {
        public String value() {
            return "plants";
        }
    }

    private static final class Plant extends EntityName {
        private Plant(String value) {
            super(value);
        }

        protected int maxLength() {
            return 96;
        }
    }

    private static SearchHit hit(String slug, MatchKind kind) {
        return new SearchHit(new EntityRef(new Plants(), new Plant(slug)), slug, kind);
    }

    @Test
    void byKind_keepsThatKind_andRefusesNone() {
        assertThat(TWO.byKind(MatchKind.PREFIX).stream()).singleElement()
                .extracting(SearchHit::matchedToken).isEqualTo("borago");
        assertThatThrownBy(() -> TWO.byKind(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void topN_takesTheFirst_andCountsANegativeNumber() {
        assertThat(TWO.topN(1).stream()).singleElement().extracting(SearchHit::matchedToken).isEqualTo("borage");
        assertThat(TWO.topN(5)).isSameAs(TWO);
        assertThat(TWO.topN(0).stream()).isEmpty();
        assertThat(counts.violations("SearchResults.topN.n")).isEmpty();

        assertThat(TWO.topN(-1).stream()).isEmpty();
        assertThat(counts.violations("SearchResults.topN.n")).hasSize(1);
    }
}
