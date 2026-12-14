package com.naturalist.sensors;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * The {@link SensorsQuery} namespace: hands out the nested queries and does nothing else.
 */
@DomainService
class SensorsQueryImpl implements SensorsQuery {

    private final SensorQuery sensorQuery;
    private final ReadingQuery readingQuery;

    SensorsQueryImpl(SensorQuery sensorQuery, ReadingQuery readingQuery) {
        this.sensorQuery = Objects.requireNonNull(sensorQuery, "sensorQuery");
        this.readingQuery = Objects.requireNonNull(readingQuery, "readingQuery");
    }

    @Override
    public SensorQuery sensors() {
        return sensorQuery;
    }

    @Override
    public ReadingQuery readings() {
        return readingQuery;
    }
}
