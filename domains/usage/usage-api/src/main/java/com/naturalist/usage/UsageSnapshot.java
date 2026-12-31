package com.naturalist.usage;

import com.naturalist.ddd.ReadModel;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

public record UsageSnapshot(Integer dailyUsed, Integer dailyLimit, Integer monthlyUsed, Integer monthlyLimit,
                            List<UserUsage> users) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .atLeast(dailyUsed, 0, "dailyUsed")
                .atLeast(dailyLimit, 0, "dailyLimit")
                .atLeast(monthlyUsed, 0, "monthlyUsed")
                .atLeast(monthlyLimit, 0, "monthlyLimit")
                .observableCollection(users, "users");
    }

    public record UserUsage(NaturalistName naturalist, Integer used, Integer limit) implements ReadModel {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityName(naturalist, "naturalist")
                    .atLeast(used, 0, "used")
                    .atLeast(limit, 0, "limit");
        }
    }
}
