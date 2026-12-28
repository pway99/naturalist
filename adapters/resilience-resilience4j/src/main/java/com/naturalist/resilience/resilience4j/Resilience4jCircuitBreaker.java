package com.naturalist.resilience.resilience4j;

import com.naturalist.observability.Observer;
import com.naturalist.resilience.CircuitBreaker;

import java.util.function.Supplier;

final class Resilience4jCircuitBreaker implements CircuitBreaker {

    private static final Observer observer = Observer.forClass(Resilience4jCircuitBreaker.class);

    private final io.github.resilience4j.circuitbreaker.CircuitBreaker delegate;

    Resilience4jCircuitBreaker(io.github.resilience4j.circuitbreaker.CircuitBreaker delegate) {
        this.delegate = delegate;
    }

    @Override
    public <T> T execute(Supplier<T> supplier) {
        observer.arguments("execute", i -> i.notNull(supplier, "supplier")).throwWhenInvalid();
        return delegate.executeSupplier(supplier);
    }

    @Override
    public void execute(Runnable runnable) {
        observer.arguments("execute", i -> i.notNull(runnable, "runnable")).throwWhenInvalid();
        delegate.executeRunnable(runnable);
    }
}
