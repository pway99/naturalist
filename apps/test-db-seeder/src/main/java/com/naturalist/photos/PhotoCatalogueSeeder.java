package com.naturalist.photos;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.function.Predicate;

/**
 * Seeds the {@code photo} table through the real RDBMS adapter (split-package with the rdbms module) from
 * {@code photos/photos.json}. {@link #seed} writes every row, for the repository contract: the naturalists' photos
 * name files no image store holds. {@link #seedCatalogue} writes only the catalogue photos (no owner, public), the
 * ones the insects, plants and arachnids catalogue images refer to, whose files the organism seeders copy into the
 * photo store's space; a deployment loads those and nothing else.
 */
public final class PhotoCatalogueSeeder {

    private PhotoCatalogueSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        insert(dataSource, database, photo -> true);
    }

    /** Writes the catalogue photos only: the rows with no owner, which the domain allows only for a public photo. */
    public static void seedCatalogue(DataSource dataSource, NaturalistDatabase database) {
        insert(dataSource, database, photo -> photo.owner() == null);
    }

    private static void insert(DataSource dataSource, NaturalistDatabase database, Predicate<Photo> which) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, PhotoMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            PhotoEntityRepositoryRdbms photos = new PhotoEntityRepositoryRdbms(session.getMapper(PhotoMapper.class));
            database.getNamed(PhotoTestEntitySource.class).entityStream().filter(which).forEach(photos::insert);
            session.commit();
        }
    }
}
