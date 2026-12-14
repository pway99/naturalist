package com.naturalist.sensors;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

/**
 * Seeds the sensors through the real RDBMS adapters (split-package with the rdbms module): the sensors first,
 * then their readings, which hold a foreign key to them.
 */
public final class SensorCatalogueSeeder {

    private SensorCatalogueSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, SensorMapper.class, SensorReadingMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            SensorEntityRepositoryRdbms sensors = new SensorEntityRepositoryRdbms(session.getMapper(SensorMapper.class));
            SensorReadingEntityRepositoryRdbms readings = new SensorReadingEntityRepositoryRdbms(session.getMapper(SensorReadingMapper.class));
            database.getNamed(SensorTestEntitySource.class).entityStream().forEach(sensors::insert);
            database.getNamed(SensorReadingTestEntitySource.class).entityStream().forEach(readings::insert);
            session.commit();
        }
    }
}
