package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import org.jspecify.annotations.Nullable;

/**
 * The records of one predicate between the searched page, on one side, and one other, by the predicate's URI. A read
 * holder only.
 */
final class EolPartnerCount {
    EolPartner.Side side;
    Long partnerPageId;
    String uri;
    Integer records;
    String firstTrait;
    Integer fromSources;
    @Nullable
    String firstFromSources;

    EolPartner toPartner() {
        return new EolPartner(side, EolPageId.of(String.valueOf(partnerPageId)), EolTermUri.of(uri), records,
                EolTraitName.of(firstTrait), fromSources,
                firstFromSources == null ? null : EolTraitName.of(firstFromSources));
    }
}
