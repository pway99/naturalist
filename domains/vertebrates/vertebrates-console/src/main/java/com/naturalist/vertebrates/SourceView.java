package com.naturalist.vertebrates;

import com.naturalist.authority.Citation;
import org.jspecify.annotations.Nullable;

/** One published source under a rank page, with what it was used for; {@code trueOf} names the rank above it is cited for. */
public record SourceView(Citation citation, @Nullable String note, @Nullable String trueOf) {
}
