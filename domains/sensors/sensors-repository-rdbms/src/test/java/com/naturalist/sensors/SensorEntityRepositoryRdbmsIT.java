package com.naturalist.sensors;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link SensorEntityRepositoryTest} behavioral contract re-run against real Postgres, including the batched
 * {@code getByZoneNames}. Requires the seeded standing DB; each test rolls back.
 */
class SensorEntityRepositoryRdbmsIT implements SensorEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public SensorsRepository.SensorRepository repository() {
        return new SensorEntityRepositoryRdbms(rdbms.mapper(SensorMapper.class));
    }
}
