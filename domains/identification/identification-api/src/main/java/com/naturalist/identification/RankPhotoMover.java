package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Who asks to move a rank photo: an admin, a naturalist, or both. The admin login is not a naturalist, so it
 * carries no name.
 *
 * @param admin       whether the caller holds the admin role
 * @param naturalist the caller as a naturalist, or null when the caller is not one
 */
public record RankPhotoMover(Boolean admin, @Nullable NaturalistName naturalist) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(admin, "admin")
                .entityNameOrNull(naturalist, "naturalist")
                .isTrue(Boolean.TRUE.equals(admin) || naturalist != null, "adminOrNaturalist");
    }
}
