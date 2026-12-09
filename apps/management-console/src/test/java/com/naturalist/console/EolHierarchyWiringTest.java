package com.naturalist.console;

import com.naturalist.authority.eol.EolHierarchyPublicationsMock;
import com.naturalist.authority.eol.hierarchy.EolHierarchyPublications;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The EOL hierarchy is wired into the console: under the mock-data doubles the query bean exists and
 * answers from the seed slice, with no database behind it.
 */
@SpringBootTest
class EolHierarchyWiringTest {

    @Autowired
    EolHierarchyQuery query;

    @Autowired
    ApplicationContext context;

    @Test
    void theHierarchyQueryAnswersFromTheSeedSlice() {
        assertThat(query.taxa().byPageId(PageIds.ApisMellifera)).isPresent();
    }

    @Test
    void theReleaseFeedIsTheFixture_soNoTestAsksZenodo() {
        assertThat(context.getBean(EolHierarchyPublications.class)).isInstanceOf(EolHierarchyPublicationsMock.class);
    }

    @Test
    void theStartupCheckRanAgainstTheFixtureFeed() {
        EolReleaseStatus status = query.releaseStatus().status();

        assertThat(status.lastSuccessAt()).isNotNull();
        assertThat(status.published()).isNotNull();
        assertThat(status.published().zenodoRecord()).isEqualTo("18341714");
    }
}
