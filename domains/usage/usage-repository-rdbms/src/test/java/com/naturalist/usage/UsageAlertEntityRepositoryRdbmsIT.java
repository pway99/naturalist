package com.naturalist.usage;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The {@link UsageAlertRepositoryTest} behavioral contract re-run against real Postgres. Like events,
 * alerts carry no persistent JSON seed — the contract inserts two fixtures into the in-memory
 * {@code source()} in a {@code @BeforeEach}, which this IT mirrors into the rolled-back DB session.
 */
class UsageAlertEntityRepositoryRdbmsIT implements UsageAlertRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public UsageRepository.AlertRepository repository() {
        return new UsageAlertEntityRepositoryRdbms(rdbms.mapper(UsageAlertMapper.class));
    }

    @BeforeEach
    @Override
    public void seedKnownAlerts() {
        UsageAlertRepositoryTest.super.seedKnownAlerts();         // populate the in-memory source()
        source().entityStream().forEach(repository()::insert);    // mirror into the rolled-back DB session
    }

    /**
     * {@code period} holds a value at {@link UsageAlert#MAX_PERIOD_LENGTH}: the DDL width is at least the
     * width the entity publishes. The entity's period format ({@code daily-<date>}, {@code monthly-<month>})
     * never reaches that width, so the row goes in through the mapper, past the entity. Runs in the
     * extension's rolled-back transaction, so {@code usage_alert} stays empty.
     */
    @Test
    void insert_periodAtTheMaximumLength_readsBack() {
        UsageAlertMapper mapper = rdbms.mapper(UsageAlertMapper.class);
        UsageAlertDbo widest = UsageAlertDbo.from(newEntity());
        String unique = RandomValue.string();
        widest.period = unique + "a".repeat(UsageAlert.MAX_PERIOD_LENGTH - unique.length());

        mapper.insert(widest);

        assertThat(mapper.selectById(widest.id).period).isEqualTo(widest.period);
    }
}
