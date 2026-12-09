package com.naturalist.eol.importer;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLandmark;
import com.naturalist.authority.eol.hierarchy.EolSynonymName;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DhRowCheckTest {

    private static DhRow accepted(String taxonId, String parent, String eolId, String landmark) {
        return new DhRow(taxonId, "", parent, "Apis mellifera Linnaeus, 1758", "Apis mellifera",
                "Linnaeus, 1758", "species", "accepted", "COL-1", "COL:1", "", eolId, landmark);
    }

    private static DhRow synonym(String taxonId, String accepted, String parent) {
        return new DhRow(taxonId, accepted, parent, "Apis cerifera Scopoli", "Apis cerifera", "Scopoli", "species",
                "not accepted", "COL-1", "COL:2", "", "", "");
    }

    private static DhRowCheck.Rejection rejectionOf(DhRow row) {
        DhRowCheck.Checked checked = DhRowCheck.check(row);
        assertThat(checked).isInstanceOf(DhRowCheck.Rejected.class);
        return ((DhRowCheck.Rejected) checked).rejection();
    }

    @Test
    void malformedTaxonId_isBadTaxonId() {
        assertThat(rejectionOf(accepted("EOL-12345", "EOL-000000541397", "7000001", "")))
                .isEqualTo(DhRowCheck.Rejection.BAD_TAXON_ID);
    }

    @Test
    void acceptedRowWithASynonymId_isBadTaxonId() {
        assertThat(rejectionOf(accepted("SYN-000000000001", "EOL-000000541397", "7000001", "")))
                .isEqualTo(DhRowCheck.Rejection.BAD_TAXON_ID);
    }

    @Test
    void doubtfulStatus_isUnknownStatus() {
        DhRow row = new DhRow("EOL-000009000002", "", "EOL-000000541397", "Statusus unknownus", "Statusus unknownus",
                "", "species", "doubtful", "patch3.2", "hand:1", "", "7000002", "");

        assertThat(rejectionOf(row)).isEqualTo(DhRowCheck.Rejection.UNKNOWN_STATUS);
    }

    @Test
    void acceptedRowWithoutParent_isAcceptedWithoutParent() {
        assertThat(rejectionOf(accepted("EOL-000009000003", "", "7000003", "")))
                .isEqualTo(DhRowCheck.Rejection.ACCEPTED_WITHOUT_PARENT);
    }

    @Test
    void synonymWithoutAccepted_isSynonymWithoutAccepted() {
        assertThat(rejectionOf(synonym("SYN-000009000004", "", "")))
                .isEqualTo(DhRowCheck.Rejection.SYNONYM_WITHOUT_ACCEPTED);
    }

    @Test
    void synonymWithAParent_isSynonymWithParent() {
        assertThat(rejectionOf(synonym("SYN-000009000005", "EOL-000000541397", "EOL-000000541397")))
                .isEqualTo(DhRowCheck.Rejection.SYNONYM_WITH_PARENT);
    }

    @Test
    void nonNumericPageId_isBadPageId() {
        assertThat(rejectionOf(accepted("EOL-000009000006", "EOL-000000541397", "12ab", "")))
                .isEqualTo(DhRowCheck.Rejection.BAD_PAGE_ID);
    }

    @Test
    void landmarkOutOfRange_isBadLandmark() {
        assertThat(rejectionOf(accepted("EOL-000009000007", "EOL-000000541397", "7000007", "9")))
                .isEqualTo(DhRowCheck.Rejection.BAD_LANDMARK);
    }

    @Test
    void blankScientificName_isBlankName() {
        DhRow row = new DhRow("EOL-000009000008", "", "EOL-000000541397", "", "", "", "species", "accepted",
                "patch3.2", "hand:1", "", "7000008", "");

        assertThat(rejectionOf(row)).isEqualTo(DhRowCheck.Rejection.BLANK_NAME);
    }

    @Test
    void eolIdNew_isAcceptedWithoutPageId() {
        DhRowCheck.Checked checked = DhRowCheck.check(accepted("EOL-000003317374", "EOL-000000085509", "new", ""));

        assertThat(checked).isInstanceOf(DhRowCheck.Accepted.class);
        assertThat(((DhRowCheck.Accepted) checked).pageId()).isNull();
    }

    @Test
    void eolIdBlank_isAcceptedWithoutPageId() {
        DhRowCheck.Checked checked = DhRowCheck.check(accepted("EOL-000003410856", "EOL-000000541170", "", ""));

        assertThat(checked).isInstanceOf(DhRowCheck.Accepted.class);
        assertThat(((DhRowCheck.Accepted) checked).pageId()).isNull();
    }

    @Test
    void rootWithoutParent_isAccepted() {
        DhRow root = new DhRow("EOL-000000000001", "", "", "Life", "Life", "", "", "accepted", "patch3.2",
                "patch3:000000000001", "https://doi.org/10.5281/zenodo.18341317", "2913056", "3");

        DhRowCheck.Checked checked = DhRowCheck.check(root);

        assertThat(checked).isEqualTo(new DhRowCheck.Accepted(root, EolTaxonName.fromTaxonId("EOL-000000000001"),
                null, EolPageId.of("2913056"), EolLandmark.of(3)));
    }

    @Test
    void wellFormedSynonym_isASynonymOfItsAcceptedTaxon() {
        DhRow row = synonym("SYN-000001680935", "EOL-000000541397", "");

        assertThat(DhRowCheck.check(row)).isEqualTo(new DhRowCheck.Synonym(row,
                EolSynonymName.fromTaxonId("SYN-000001680935"), "eol-000000541397"));
    }

    @Test
    void acceptedRow_carriesItsParentAsASlug() {
        DhRowCheck.Checked checked = DhRowCheck.check(accepted("EOL-000001071526", "EOL-000000987355", "1045608", ""));

        assertThat(((DhRowCheck.Accepted) checked).parent()).isEqualTo("eol-000000987355");
        assertThat(((DhRowCheck.Accepted) checked).landmark()).isNull();
    }

    /** The hand-written rejection fixture: one row per Rejection, in the enum's order. */
    @Test
    void rejectionFixture_givesEachRejectionOnce() throws IOException {
        List<DhRowCheck.Rejection> rejections = new ArrayList<>();
        try (InputStream in = DhRowCheckTest.class.getResourceAsStream("/dh-fixture/rejections.tsv");
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            DhColumns columns = DhColumns.of(reader.readLine());
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                rejections.add(rejectionOf(columns.row(line)));
            }
        }

        assertThat(rejections).containsExactly(DhRowCheck.Rejection.values());
    }
}
