package com.naturalist.insects;

import com.naturalist.authority.Citation;
import com.naturalist.authority.OnlineSource;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.CitationCollection;
import com.naturalist.library.CitationQuery;
import com.naturalist.observability.Level;
import com.naturalist.test.context.Wired;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectCitationQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectCitationQueryImpl insectCitationQuery;

    @Wired
    CitationAssociationQuery citationAssociationQuery;

    @Wired
    CitationQuery citationQuery;

    @Wired
    InsectAncestryResolver ancestryResolver;

    @Test
    void findByRankName_rejectsNull() {
        assertThatThrownBy(() -> insectCitationQuery.findByRankName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rankName");
    }

    @Test
    void findByRankName_orderWithCitation_returnsCitation() {
        InsectCitations view = insectCitationQuery.findByRankName(
                InsectOrderName.of("lepidoptera"));

        assertThat(view.subject().value()).isEqualTo("lepidoptera");
        assertThat(view.citations()).hasSize(1);
        assertThat(NamedValues.value(view.citations().getFirst().citation().name()))
                .isEqualTo("eol-lepidoptera-747");
        assertThat(view.citations().getFirst().attachedAt().value())
                .isEqualTo("lepidoptera");
    }

    @Test
    void findByRankName_familyInheritsFromOrder() {
        InsectCitations view = insectCitationQuery.findByRankName(
                InsectFamilyName.of("papilionidae"));

        assertThat(view.subject().value()).isEqualTo("papilionidae");
        assertThat(view.citations()).hasSize(2);
        assertThat(view.citations())
                .extracting(c -> c.attachedAt().value())
                .containsExactlyInAnyOrder("papilionidae", "lepidoptera");
    }

    @Test
    void findByRankName_speciesInheritsFullChain() {
        InsectCitations view = insectCitationQuery.findByRankName(
                InsectSpeciesName.of("battus-philenor"));

        assertThat(view.subject().value()).isEqualTo("battus-philenor");
        assertThat(view.citations()).hasSize(2);
        assertThat(view.citations())
                .extracting(c -> c.attachedAt().value())
                .containsExactlyInAnyOrder("papilionidae", "lepidoptera");
    }

    @Test
    void findByRankName_orderWithNoCitations_returnsEmpty() {
        // Use an order with no citation associations
        InsectCitations view = insectCitationQuery.findByRankName(
                InsectOrderName.of("coleoptera"));

        assertThat(view.citations()).isEmpty();
    }

    /**
     * A citation the library hands back invalid (here, with a blank title) is counted as {@code citation.title}
     * where it is read and left out; its association, now dangling, is counted as {@code citationResolved} too.
     */
    @Test
    void findByRankName_countsAndLeavesOutAnInvalidCitation() {
        InsectCitationQueryImpl query = new InsectCitationQueryImpl(
                citationAssociationQuery, withBlankTitles(citationQuery), ancestryResolver);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        InsectCitations view;
        try {
            view = query.findByRankName(InsectOrderName.of("lepidoptera"));
        } finally {
            Metrics.removeRegistry(meters);
        }

        assertThat(view.citations()).as("the invalid citation is left out").isEmpty();
        for (String name : List.of("citation.title", "citationResolved")) {
            Counter counter = meters.find("naturalist.invariant.check")
                    .tag("name", "InsectCitationQueryImpl.findByAncestry." + name)
                    .tag("kind", "state")
                    .tag("level", Level.WARN.tagValue())
                    .tag("outcome", "violated")
                    .counter();
            assertThat(counter).as(name).isNotNull();
            assertThat(counter.count()).as(name).isEqualTo(1.0);
        }
    }

    /** {@code delegate}, except that every citation {@code findByNameSet} answers carries a blank title. */
    private static CitationQuery withBlankTitles(CitationQuery delegate) {
        return (CitationQuery) Proxy.newProxyInstance(CitationQuery.class.getClassLoader(),
                new Class<?>[]{CitationQuery.class}, (proxy, method, args) -> {
                    Object answer;
                    try {
                        answer = method.invoke(delegate, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                    if (!method.getName().equals("findByNameSet")) {
                        return answer;
                    }
                    List<Citation> blanked = ((CitationCollection) answer).stream()
                            .map(c -> (Citation) new OnlineSource(c.name(), c.authorityReference(), " ", null, null, null))
                            .toList();
                    return CitationCollection.of(blanked);
                });
    }
}
