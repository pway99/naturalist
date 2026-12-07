package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The spiders moved out of insects into arachnids, and the app-level {@code catalog_search_token} fan-in view
 * (applied last by {@code CatalogSeeding}) must follow them: one species slug, one domain.
 */
class ArachnidsCatalogFanInIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private long slugRows(String domain, String slug) throws SQLException {
        try (PreparedStatement statement = rdbms.connection().prepareStatement(
                     "SELECT count(*) FROM catalog_search_token WHERE domain = ? AND slug = ? AND is_slug")) {
            statement.setString(1, domain);
            statement.setString(2, slug);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    @Test
    void theSpiderIsCatalogedUnderArachnids() throws SQLException {
        assertThat(slugRows("arachnids", "misumessus-oblongus")).isEqualTo(1);
    }

    @Test
    void theSpiderIsNoLongerCatalogedUnderInsects() throws SQLException {
        assertThat(slugRows("insects", "misumessus-oblongus")).isZero();
    }
}
