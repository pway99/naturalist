package com.naturalist.zone;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

/**
 * Test data source for {@link ZonePhoto}: three photos of the back yard (two taken on the same day) and one of Box 1,
 * named for files that no image store holds. Backing catalog: {@code zone/zone-photos.json}.
 */
public class ZonePhotoTestEntitySource extends TestEntitySource<ZonePhotoId, ZonePhoto> {

    public ZonePhotoTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("zone/zone-photos.json");
    }

    @Override
    protected List<ForeignKeyConstraint<ZonePhoto, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "zone",
                ZonePhoto::zone,
                ZoneInfoTestEntitySource.class));
    }
}
