package com.naturalist.resilience.resilience4j;

import com.naturalist.observability.Observer;
import com.naturalist.resilience.Retry;

import java.util.function.Supplier;

final class Resilience4jRetry implements Retry {

    private static final Observer observer = Observer.forClass(Resilience4jRetry.class);

    private final io.github.resilience4j.retry.Retry delegate;

    Resilience4jRetry(io.github.resilience4j.retry.Retry delegate) {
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
