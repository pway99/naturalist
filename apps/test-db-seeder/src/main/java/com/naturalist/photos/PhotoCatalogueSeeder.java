package com.naturalist.photos;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

/**
 * Seeds the {@code photo} table through the real RDBMS adapter (split-package with the rdbms module) from
 * {@code photos/photos.json}: rows only, naming files no image store holds, for the repository contract.
 */
public final class PhotoCatalogueSeeder {

    private PhotoCatalogueSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, PhotoMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            PhotoEntityRepositoryRdbms photos = new PhotoEntityRepositoryRdbms(session.getMapper(PhotoMapper.class));
            database.getNamed(PhotoTestEntitySource.class).entityStream().forEach(photos::insert);
            session.commit();
        }
    }
}
