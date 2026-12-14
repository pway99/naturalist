package com.naturalist.zone;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

/**
 * Seeds the zone catalogue through the real RDBMS adapters (split-package with the rdbms module): the
 * zones first, then their sub-zones, which hold a foreign key to them.
 */
public final class ZoneCatalogueSeeder {

    private ZoneCatalogueSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ZoneInfoMapper.class, SubZoneMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ZoneInfoEntityRepositoryRdbms zones = new ZoneInfoEntityRepositoryRdbms(session.getMapper(ZoneInfoMapper.class));
            SubZoneEntityRepositoryRdbms subZones = new SubZoneEntityRepositoryRdbms(session.getMapper(SubZoneMapper.class));
            database.getNamed(ZoneInfoTestEntitySource.class).entityStream().forEach(zones::insert);
            database.getNamed(SubZoneTestEntitySource.class).entityStream().forEach(subZones::insert);
            session.commit();
        }
    }
}
