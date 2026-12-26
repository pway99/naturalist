package com.naturalist.chemistry.product;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingCollections_areReadAsEmpty() {
        Product product = new ProductDbo().toEntity(null, null);

        assertThat(product.compounds()).isEmpty();
        assertThat(product.properties()).isEmpty();
    }
}
