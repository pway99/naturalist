package com.naturalist.console;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The EOL hierarchy is wired into the console: under the mock-data doubles the query bean exists and
 * answers from the seed slice, with no database behind it.
 */
@SpringBootTest
class EolHierarchyWiringTest {

    @Autowired
    EolHierarchyQuery query;

    @Test
    void theHierarchyQueryAnswersFromTheSeedSlice() {
        assertThat(query.taxa().byPageId(PageIds.ApisMellifera)).isPresent();
    }
}
