package com.naturalist.resilience.resilience4j;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;

import java.util.function.Supplier;

/**
 * Bridges the kernel {@link Bulkhead} to Resilience4j. A full bulkhead is refused with the kernel's
 * {@link BulkheadFullException}, counted here first (J2) as the {@code execute} decision
 * {@code withinCapacity[<bulkhead>]} at WARN, so a caller that does not count its own refusal is
 * still seen. Callers keep their own endpoint-named counts.
 */
final class Resilience4jBulkhead implements Bulkhead {

    private static final Observer observer = Observer.forClass(Resilience4jBulkhead.class);

    private final io.github.resilience4j.bulkhead.Bulkhead delegate;

    Resilience4jBulkhead(io.github.resilience4j.bulkhead.Bulkhead delegate) {
        this.delegate = delegate;
    }

    @Override
    public <T> T execute(Supplier<T> supplier) {
        MethodObserver methodObserver = observer.forMethod("execute");
        methodObserver.arguments(i -> i.notNull(supplier, "supplier")).throwWhenInvalid();
        try {
            return delegate.executeSupplier(supplier);
        } catch (io.github.resilience4j.bulkhead.BulkheadFullException full) {
            methodObserver.refused("withinCapacity[" + delegate.getName() + "]").observe(Level.WARN);
            throw bulkheadFull();
        }
    }

    @Override
    public void execute(Runnable runnable) {
        MethodObserver methodObserver = observer.forMethod("execute");
        methodObserver.arguments(i -> i.notNull(runnable, "runnable")).throwWhenInvalid();
        try {
            delegate.executeRunnable(runnable);
        } catch (io.github.resilience4j.bulkhead.BulkheadFullException full) {
            methodObserver.refused("withinCapacity[" + delegate.getName() + "]").observe(Level.WARN);
            throw bulkheadFull();
        }
    }

    /** The kernel exception a refusal throws. */
    private BulkheadFullException bulkheadFull() {
        String name = delegate.getName();
        return new BulkheadFullException("Bulkhead full for strategy '" + name + "'", name);
    }
}
