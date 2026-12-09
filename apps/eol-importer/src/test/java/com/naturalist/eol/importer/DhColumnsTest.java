package com.naturalist.eol.importer;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DhColumnsTest {

    /** The 3.2 header, shuffled as the fixture holds it. */
    private static String fixtureHeader() throws IOException {
        try (InputStream in = DhColumnsTest.class.getResourceAsStream("/dh-fixture/taxon.tsv");
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return reader.readLine();
        }
    }

    @Test
    void shuffled32Header_mapsEveryColumn() throws IOException {
        DhColumns columns = DhColumns.of(fixtureHeader());

        DhRow row = columns.row(String.join("\t", "Cystopteridaceae (Payer) Shmakov", "EOL-000000508545", "6359846",
                "family", "EOL-000000506398", "Payer", "accepted", "Life|Cellular Organisms", "", "COL:B8WSB", "2",
                "(Payer) Shmakov", "COL-1140", "https://www.catalogueoflife.org/data/taxon/B8WSB"));

        assertThat(row).isEqualTo(new DhRow("EOL-000000508545", "", "EOL-000000506398",
                "Cystopteridaceae (Payer) Shmakov", "Payer", "(Payer) Shmakov", "family", "accepted", "COL-1140",
                "COL:B8WSB", "https://www.catalogueoflife.org/data/taxon/B8WSB", "6359846", "2"));
    }

    @Test
    void olderHeaderWithAuthority_mapsAuthorship() {
        DhColumns columns = DhColumns.of(String.join("\t", "taxonID", "acceptedNameUsageID", "parentNameUsageID",
                "scientificName", "higherClassification", "taxonRank", "taxonomicStatus", "datasetID", "source",
                "furtherInformationURL", "canonicalName", "authority", "eolID", "Landmark"));

        DhRow row = columns.row(String.join("\t", "EOL-000000000001", "", "", "Life", "", "", "accepted", "patch",
                "patch:1", "", "Life", "Someone, 1900", "2913056", "3"));

        assertThat(row.authorship()).isEqualTo("Someone, 1900");
        assertThat(row.landmark()).isEqualTo("3");
        assertThat(row.eolId()).isEqualTo("2913056");
    }

    @Test
    void headerMissingColumns_isRefusedNamingEachOne() {
        String header = String.join("\t", "taxonID", "acceptedNameUsageID", "parentNameUsageID", "scientificName",
                "canonicalName", "scientificNameAuthorship", "taxonRank", "taxonomicStatus", "datasetID", "source",
                "furtherInformationURL");

        assertThatThrownBy(() -> DhColumns.of(header))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("eolID")
                .hasMessageContaining("Landmark");
    }

    @Test
    void shortLine_readsMissingTrailingCellsAsBlank() throws IOException {
        DhColumns columns = DhColumns.of(fixtureHeader());

        DhRow row = columns.row(String.join("\t", "Life", "EOL-000000000001", "2913056"));

        assertThat(row.taxonId()).isEqualTo("EOL-000000000001");
        assertThat(row.furtherInformationUrl()).isEmpty();
    }
}
