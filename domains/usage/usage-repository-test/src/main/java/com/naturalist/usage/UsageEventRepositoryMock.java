package com.naturalist.usage;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.naturalist.NaturalistName;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@MockDomainService
class UsageEventRepositoryMock
        extends AbstractTestEntityRepository<UsageEventId, UsageEvent, UsageEventTestEntitySource>
        implements UsageRepository.EventRepository {

    UsageEventRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<UsageEvent> findByCounterSince(UsageCounterName counter,
                                               @Nullable NaturalistName naturalist,
                                               Instant since) {
        observer().arguments("findByCounterSince", i -> i
                .identifier(counter, "counter")
                .identifierOrNull(naturalist, "naturalist")
                .notNull(since, "since"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(e -> e.counterName().equals(counter)
                        && !e.instant().isBefore(since)
                        && (naturalist == null || e.naturalist().equals(naturalist)))
                .toList();
    }

    @Override
    public Optional<UsageEvent> deleteLatest(UsageCounterName counter, NaturalistName naturalist) {
        observer().arguments("deleteLatest", i -> i
                .identifier(counter, "counter")
                .identifier(naturalist, "naturalist"))
                .throwWhenInvalid();
        Optional<UsageEvent> latest = testEntitySource().entityStream()
                .filter(e -> e.counterName().equals(counter) && e.naturalist().equals(naturalist))
                .max(Comparator.comparing(UsageEvent::instant));
        latest.ifPresent(e -> testEntitySource().delete(Set.of(e.id())));
        return latest;
    }
}
