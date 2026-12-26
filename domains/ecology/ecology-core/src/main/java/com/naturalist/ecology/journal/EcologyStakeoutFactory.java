package com.naturalist.ecology.journal;

import com.naturalist.data.Page;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.only;

/**
 * Assembles whole {@link Stakeout}s from their roots: one batched read of the finds of every root in hand, keyed on
 * the id set, so a read of any number of stakeouts costs the infos' read plus one. A find without its stakeout's id is
 * counted and left out; the rest are handed on as read, and the consumer observes the stakeouts it gets back.
 */
@DomainService
class EcologyStakeoutFactory {

    private static final Observer observer = Observer.forClass(EcologyStakeoutFactory.class);

    private final JournalRepository.StakeoutFindRepository finds;

    EcologyStakeoutFactory(JournalRepository.StakeoutFindRepository finds) {
        this.finds = finds;
    }

    /** The stakeouts of the roots, in the roots' order, each with its finds in the order they were recorded. */
    List<Stakeout> assemble(List<StakeoutInfo> infos) {
        MethodObserver methodObserver = observer.forMethod("assemble");
        // a read-side assembler carries on: no roots are counted and answered with none
        if (methodObserver.arguments(i -> i
                .notNull(infos, "infos"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        // only the id is needed here: a root whose id cannot key the finds read is counted and kept, with no finds, for
        // its consumer to observe; a null root is counted and left out below
        Set<StakeoutId> ids = infos.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, info) -> i
                        .namedEntity(info, "info", only(StakeoutInfo::id))))
                .map(StakeoutInfo::id)
                .collect(Collectors.toSet());
        // a find read without its stakeout's id is counted and left out
        Map<StakeoutId, List<StakeoutFind>> byStakeout = ids.isEmpty() ? Collections.<StakeoutId, List<StakeoutFind>>emptyMap() : finds.getByStakeouts(ids).stream()
                .filter(methodObserver.validState(Level.WARN, (s, find) -> s
                        .namedEntity(find, "find", only(StakeoutFind::stakeoutId))))
                .collect(Collectors.groupingBy(StakeoutFind::stakeoutId));
        return infos.stream()
                .filter(Objects::nonNull)
                .map(info -> Stakeout.of(info, byStakeout.getOrDefault(info.id(), List.of())))
                .toList();
    }

    /** The page of roots as a page of stakeouts: the same position, one batched read of the finds. */
    Page<Stakeout> assemble(Page<StakeoutInfo> infos) {
        observer.arguments("assemble", i -> i
                .valueObject(infos, "infos"))
                .throwWhenInvalid();
        return new Page<>(assemble(infos.content()), infos.pageNumber(), infos.pageSize(), infos.pagesAheadKnown(),
                infos.moreBeyondLookahead());
    }
}
