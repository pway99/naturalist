package com.naturalist.arachnids;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArachnidEolPageQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidQuery query;

    private static final ArachnidOrderName ORDER = ArachnidOrderName.of("araneae");
    private static final ArachnidSpeciesName SPECIES = ArachnidSpeciesName.of("argiope-aurantia");
    private static final EolPageId ORDER_PAGE = EolPageId.of("166");
    private static final EolPageId SPECIES_PAGE = EolPageId.of("1194666");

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
    void pagesOf_known() {
        assertThat(query.eolPages().pagesOf(Set.of(ORDER, SPECIES)))
                .isEqualTo(Map.of(ORDER, ORDER_PAGE, SPECIES, SPECIES_PAGE));
    }

    @Test
    void pagesOf_notFound() {
        assertThat(query.eolPages().pagesOf(Set.of(ArachnidOrderName.of("not-an-order-xx")))).isEmpty();
    }

    @Test
    void pagesOf_null() {
        assertThatThrownBy(() -> query.eolPages().pagesOf(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("ranks");
    }
}
