package com.naturalist.sensors;

import com.naturalist.infrastructure.DomainService;


/**
 * The {@link SensorsQuery} namespace: hands out the nested queries and does nothing else.
 */
@DomainService
class SensorsQueryImpl implements SensorsQuery {

    private final SensorQuery sensorQuery;
    private final ReadingQuery readingQuery;

    SensorsQueryImpl(SensorQuery sensorQuery, ReadingQuery readingQuery) {
        this.sensorQuery = sensorQuery;
        this.readingQuery = readingQuery;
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
