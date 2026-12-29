package com.naturalist.vertebrates;

import com.naturalist.catalog.DomainId;
import com.naturalist.infrastructure.DomainService;

/** The vertebrates domain, see {@code domains/vertebrates/}: the birds and reptiles, their ranks and their facts. */
@DomainService
public record VertebratesDomain() implements DomainId {

    @Override
    public String value() {
        return "vertebrates";
    }

    @Override
    public String toString() {
        return value();
    }
}
