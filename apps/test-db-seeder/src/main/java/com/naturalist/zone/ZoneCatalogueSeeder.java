package com.naturalist.zone;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

/**
 * Seeds the zone catalogue through the real RDBMS adapters (split-package with the rdbms module): the
 * zones first, then their sub-zones and photos, which hold a foreign key to them.
 */
public final class ZoneCatalogueSeeder {

    private ZoneCatalogueSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ZoneInfoMapper.class, SubZoneMapper.class,
                ZonePhotoMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ZoneInfoEntityRepositoryRdbms zones = new ZoneInfoEntityRepositoryRdbms(session.getMapper(ZoneInfoMapper.class));
            SubZoneEntityRepositoryRdbms subZones = new SubZoneEntityRepositoryRdbms(session.getMapper(SubZoneMapper.class));
            ZonePhotoEntityRepositoryRdbms photos = new ZonePhotoEntityRepositoryRdbms(session.getMapper(ZonePhotoMapper.class));
            database.getNamed(ZoneInfoTestEntitySource.class).entityStream().forEach(zones::insert);
            database.getNamed(SubZoneTestEntitySource.class).entityStream().forEach(subZones::insert);
            database.getNamed(ZonePhotoTestEntitySource.class).entityStream().forEach(photos::insert);
            session.commit();
        }
    }
}
