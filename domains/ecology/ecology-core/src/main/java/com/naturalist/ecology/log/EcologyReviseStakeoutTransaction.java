package com.naturalist.ecology.log;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Stores a corrected stakeout atomically: its info is updated and its finds replaced wholesale (every stored find of
 * the stakeout removed, then each of the corrected ones inserted).
 */
@DomainService
class EcologyReviseStakeoutTransaction extends Transaction<Stakeout> {

    private final LogRepository.StakeoutInfoRepository infos;
    private final LogRepository.StakeoutFindRepository finds;

    EcologyReviseStakeoutTransaction(LogRepository.StakeoutInfoRepository infos,
                                     LogRepository.StakeoutFindRepository finds) {
        this.infos = Objects.requireNonNull(infos, "infos");
        this.finds = Objects.requireNonNull(finds, "finds");
    }

    @Override
    protected void doExecute(Stakeout stakeout) {
        infos.update(stakeout.info());
        finds.deleteByStakeout(stakeout.info().id());
        stakeout.finds().forEach(finds::insert);
    }
}
