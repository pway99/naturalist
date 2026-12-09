package com.naturalist.console.admin;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery.ReleaseStatusQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus.Verdict;
import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code /admin/eol-hierarchy} over a scripted release status. */
@SpringBootTest
class AdminEolHierarchyControllerWebMvcTest {

    private static final Instant CHECKED = Instant.parse("2026-12-09T04:23:00Z");
    private static final PublishedRelease V33 = PublishedRelease.of("19000001", "EOL Dynamic Hierarchy version 3.3",
            LocalDate.of(2026, 11, 2), "eolDH33.zip", "0123456789abcdef0123456789abcdef", 210000000L);

    @TestConfiguration
    static class ScriptedStatus {
        static final AtomicReference<EolReleaseStatus> STATUS =
                new AtomicReference<>(EolReleaseStatus.notYetChecked(Instant.parse("2026-12-09T04:23:00Z")));

        @Bean
        @Primary
        ReleaseStatusQuery scriptedReleaseStatus() {
            return STATUS::get;
        }
    }

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ScriptedStatus.STATUS.set(EolReleaseStatus.notYetChecked(CHECKED));
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static EolHierarchyRelease live(String zenodoRecord, String version) {
        return new EolHierarchyRelease(EolReleaseName.forVersion(version), version, zenodoRecord,
                "e53a374ec9bfd8377923c4bbc4e92ac8", Instant.parse("2026-12-08T00:00:00Z"), 2551661L, 2164778L);
    }

    private String page(EolReleaseStatus status) throws Exception {
        ScriptedStatus.STATUS.set(status);
        return mockMvc.perform(get("/admin/eol-hierarchy").with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void anonymous_isSentToLogin() throws Exception {
        mockMvc.perform(get("/admin/eol-hierarchy"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void newerVersion_showsBothVersions_theRecordLink_andTheImportCommands() throws Exception {
        String html = page(new EolReleaseStatus(live("18341714", "3.2"), V33, Verdict.NEWER_VERSION, CHECKED, CHECKED));

        assertThat(html).contains("3.2").contains("3.3");
        assertThat(html).contains("https://zenodo.org/records/19000001");
        assertThat(html).contains("eol-importer load --archive eolDH33.zip --version 3.3 --zenodo-record 19000001"
                + " --md5 0123456789abcdef0123456789abcdef");
        assertThat(html).contains("eol-importer promote");
    }

    @Test
    void newerVersion_showsTheLiveCounts_andThePublishedFile() throws Exception {
        String html = page(new EolReleaseStatus(live("18341714", "3.2"), V33, Verdict.NEWER_VERSION, CHECKED, CHECKED));

        assertThat(html).contains("2551661").contains("2164778");
        assertThat(html).contains("eolDH33.zip").contains("210000000");
    }

    @Test
    void newUpload_showsNoCommands() throws Exception {
        String html = page(new EolReleaseStatus(live("18341629", "3.3"), V33, Verdict.NEW_UPLOAD, CHECKED, CHECKED));

        assertThat(html).doesNotContain("eol-importer");
    }

    @Test
    void notImportedWithNoPublishedVersion_showsNoLoadCommand() throws Exception {
        PublishedRelease versionless = PublishedRelease.of("13239662", "EOL Dynamic Hierarchy",
                LocalDate.of(2026, 1, 22), "eolDH.zip", "0123456789abcdef0123456789abcdef", 1L);

        String html = page(new EolReleaseStatus(null, versionless, Verdict.NOT_IMPORTED, CHECKED, CHECKED));

        assertThat(html).doesNotContain("eol-importer").contains("version could not be read");
    }

    @Test
    void invalidStatus_rendersTheUnknownPage_andIsObserved() throws Exception {
        String html = page(new EolReleaseStatus(live("19000001", "3.3"), null, Verdict.CURRENT, CHECKED, null));

        assertThat(html).contains("Unknown").doesNotContain("eol-importer");
        assertThat(counts.violationsUnder("AdminEolHierarchyController.page")).isNotEmpty();
    }

    @Test
    void unknownAfterASuccess_showsWhenItLastChecked_andNoErrorStatus() throws Exception {
        String html = page(new EolReleaseStatus(live("19000001", "3.3"), V33, Verdict.UNKNOWN,
                Instant.parse("2026-12-10T04:23:00Z"), CHECKED));

        assertThat(html).contains("last checked successfully").contains("2026-12-09");
        assertThat(html).doesNotContainIgnoringCase("error").doesNotContainIgnoringCase("failed");
    }

    @Test
    void notImported_saysNoReleaseIsLoaded_andShowsTheFirstLoad() throws Exception {
        String html = page(new EolReleaseStatus(null, V33, Verdict.NOT_IMPORTED, CHECKED, CHECKED));

        assertThat(html).contains("No release is loaded").contains("eol-importer load --archive eolDH33.zip");
    }

    @Test
    void thePageHasNoFormAndNoButton() throws Exception {
        String html = page(new EolReleaseStatus(live("18341714", "3.2"), V33, Verdict.NEWER_VERSION, CHECKED, CHECKED));

        int from = html.indexOf("<section class=\"admin-eol-hierarchy\"");
        int to = html.indexOf("</section>", from);
        assertThat(from).isGreaterThan(-1);
        assertThat(html.substring(from, to)).doesNotContain("<form").doesNotContain("<button");
    }
}
