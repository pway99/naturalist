package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import java.util.List;
import java.lang.reflect.Proxy;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectEolPageQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery query;

    private static final InsectOrderName ORDER = InsectOrderName.of("diptera");
    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("battus-philenor");
    private static final EolPageId ORDER_PAGE = EolPageId.of("421");
    private static final EolPageId SPECIES_PAGE = EolPageId.of("130502");

    @Test
    void ranksOnPages_known() {
        assertThat(query.eolPages().ranksOnPages(Set.of(ORDER_PAGE, SPECIES_PAGE)))
                .isEqualTo(Map.of(ORDER_PAGE, ORDER, SPECIES_PAGE, SPECIES));
    }

    @Test
    void ranksOnPages_notFound() {
        assertThat(query.eolPages().ranksOnPages(Set.of(EolPageId.of("999999999999")))).isEmpty();
    }

    @Test
    void ranksOnPages_null() {
        assertThatThrownBy(() -> query.eolPages().ranksOnPages(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pages");
    }

    @Test
    void ranksOnPages_invalidPage() {
        assertThatThrownBy(() -> query.eolPages().ranksOnPages(Set.of(EolPageId.of("not-a-page"))))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pages");
    }

    @Test
    void pagesOf_known() {
        assertThat(query.eolPages().pagesOf(Set.of(ORDER, SPECIES)))
                .isEqualTo(Map.of(ORDER, ORDER_PAGE, SPECIES, SPECIES_PAGE));
    }

    @Test
    void pagesOf_notFound() {
        assertThat(query.eolPages().pagesOf(Set.of(InsectOrderName.of("not-an-order-xx")))).isEmpty();
    }

    @Test
    void pagesOf_null() {
        assertThatThrownBy(() -> query.eolPages().pagesOf(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("ranks");
    }

    @Test
    void ranksOnPages_pageHeldByTwoTables_keepsTheFirstRankAndWarns() {
        EolPageId shared = EolPageId.of("777");
        InsectOrderInfo order = query.orders().getByName(InsectOrderName.of("diptera")).orElseThrow().withEolPage(shared);
        InsectGenusInfo genus = query.genera().getByName(InsectGenusName.of("battus")).orElseThrow().withEolPage(shared);
        InsectEolPageQueryImpl over = new InsectEolPageQueryImpl(
                reading(InsectRepository.SpeciesRepository.class, List.of()),
                reading(InsectRepository.GenusRepository.class, List.of(genus)),
                reading(InsectRepository.FamilyRepository.class, List.of()),
                reading(InsectRepository.OrderRepository.class, List.of(order)));

        assertThat(over.ranksOnPages(Set.of(shared))).isEqualTo(Map.of(shared, order.name()));
        assertThat(nte.counts().violationsUnder("InsectEolPageQueryImpl.ranksOnPages.pageHeldByOneRank"))
                .isNotEmpty().extracting(ObserverCount::level).containsOnly("warn");
    }

    /** A repository answering {@code getByEolPages} with {@code held} whatever the pages; it supports nothing else. */
    @SuppressWarnings("unchecked")
    private static <R> R reading(Class<R> type, List<?> held) {
        return (R) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals("getByEolPages")) {
                return held;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
