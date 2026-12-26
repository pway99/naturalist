package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * A photo as {@link RankPhotoKeeper#find} found it on one rank, and what its keeper needs to take it off again, so
 * nothing is read a second time for that.
 *
 * @param subject the rank the photo is on
 * @param photo   the photo, or null when a row of it cannot be read: it is on the rank, and may not be offered to move
 * @param rows    the keeper's own: the rows {@link RankPhotoKeeper#remove} takes away. Only the keeper reads and checks it
 * @param <P>     the keeper's type for those rows
 */
public record FoundRankPhoto<P>(EntityRef subject, @Nullable RankPhoto photo, P rows) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .readModelOrNull(photo, "photo")
                .isTrue(photo == null || Objects.equals(subject, photo.subject()), "photoOnSubject")
                .notNull(rows, "rows");
    }
}
