package com.naturalist.ecology.journal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.SightingPhotoId;

import java.util.List;

/**
 * Test data source for {@link SightingPhoto}: four photos, two on each of two pipevine swallowtail sightings,
 * named for the seed photographs in the insects image store; the third (egg laying) shows the swallowtail and is
 * submitted for review for it. Backing catalog:
 * {@code ecology/journal/sighting-photos.json}.
 */
public class EcologySightingPhotoTestEntitySource extends TestEntitySource<SightingPhotoId, SightingPhoto> {

    public EcologySightingPhotoTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("ecology/journal/sighting-photos.json");
    }

    @Override
    protected ObjectMapper mapper() {
        return EcologyEntityRefJson.mapper();
    }

    @Override
    protected List<ForeignKeyConstraint<SightingPhoto, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "sightingId",
                SightingPhoto::sightingId,
                EcologySightingTestEntitySource.class));
    }
}
