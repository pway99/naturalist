package com.naturalist.arachnids;

import com.naturalist.catalog.DomainId;
import com.naturalist.infrastructure.DomainService;

/**
 * The arachnids domain — see {@code domains/arachnids/}. Hosts the order, family, genus and
 * species records for spiders, harvestmen, mites and pseudoscorpions, and their
 * observations and images.
 * <p>
 * Owned by {@code arachnids-api} per the "open {@link DomainId}" decision: each domain
 * ships its own slug-bearing subtype, the kernel knows the names of no domains, and the
 * catalog assembly enforces slug uniqueness across registered subtypes at startup.
 */
@DomainService
public record ArachnidsDomain() implements DomainId {

    @Override
    public String value() {
        return "arachnids";
    }

    @Override
    public String toString() {
        return value();
    }
}
