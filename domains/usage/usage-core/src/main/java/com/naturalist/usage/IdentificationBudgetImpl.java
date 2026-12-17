package com.naturalist.usage;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;

import java.util.Objects;

/**
 * Narrow write seam for insects: forwards to {@link UsageCommand#reserve}. Kept as
 * its own thin adapter (rather than having insects depend on {@link UsageCommand}
 * directly) so the wider command surface — {@code acknowledge},
 * {@code claimUnsentAlerts} — never leaks across the domain boundary insects
 * consumes.
 */
@DomainService
class IdentificationBudgetImpl implements IdentificationBudget {

    private static final Observer observer = Observer.forClass(IdentificationBudgetImpl.class);
    private final UsageCommand usageCommand;

    IdentificationBudgetImpl(UsageCommand usageCommand) {
        this.usageCommand = Objects.requireNonNull(usageCommand, "usageCommand");
    }

    @Override
    public void reserve(NaturalistName naturalist) {
        usageCommand.reserve(naturalist);
    }

    @Override
    public void release(NaturalistName naturalist) {
        observer.arguments("release", i -> i.identifier(naturalist, "naturalist")).throwWhenInvalid();
        usageCommand.release(naturalist);
    }

    @Override
    public void refused(NaturalistName naturalist) {
        usageCommand.refused(naturalist);
    }
}
