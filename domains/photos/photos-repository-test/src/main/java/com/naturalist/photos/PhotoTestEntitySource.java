package com.naturalist.photos;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

/**
 * Test data source for {@link Photo}: Patrick's private photo, Delia's private photo, one public catalogue photo
 * with no owner and Patrick's shared photo, named for files that no image store holds. The owner is a cross-domain
 * reference, so it declares no foreign key. Backing catalog: {@code photos/photos.json}.
 */
public class PhotoTestEntitySource extends TestEntitySource<PhotoId, Photo> {

    public PhotoTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("photos/photos.json");
    }
}
