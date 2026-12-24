package com.naturalist.events;

import java.util.concurrent.Executor;

final class ImmediateDomainEvents extends Subscriptions {

    @Override
    Executor lane(Class<?> type) {
        return Runnable::run;
    }
}
