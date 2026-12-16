package com.naturalist.photos;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;

/** Multi-result return type for {@link Photo} (ADR-011). */
public final class PhotoCollection extends BehavioralCollection<Photo> {

    PhotoCollection(Collection<Photo> photos) {
        super(photos);
    }

    public static PhotoCollection of(Collection<Photo> photos) {
        return new PhotoCollection(photos);
    }

    public static PhotoCollection empty() {
        return new PhotoCollection(List.of());
    }
}
