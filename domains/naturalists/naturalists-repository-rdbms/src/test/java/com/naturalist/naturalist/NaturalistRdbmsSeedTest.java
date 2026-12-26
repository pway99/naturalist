package com.naturalist.naturalist;

import com.naturalist.exception.InvariantViolationException;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NaturalistRdbmsSeedTest {

    @Test
    void seed_anInvalidNaturalist_isRefusedBeforeTheDatabaseIsOpened() {
        Naturalist nameless = new Naturalist(null, null, null, null, null, null, null, null);

        // the data source has no driver, so opening it would fail another way
        assertThatThrownBy(() -> NaturalistRdbmsSeed.seed(new UnpooledDataSource(), List.of(nameless)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("naturalists");
    }
}
