package com.naturalist.seeder;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.photos.PhotoCatalogueSeeder;

import javax.sql.DataSource;

/** Seeds the photos domain: the {@code photo} table and its fixture rows. */
final class PhotosSeeding {

    private PhotosSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/photos.sql");
        PhotoCatalogueSeeder.seed(dataSource, database);
    }
}
