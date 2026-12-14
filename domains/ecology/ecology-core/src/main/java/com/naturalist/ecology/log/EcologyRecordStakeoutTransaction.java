package com.naturalist.ecology.log;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/** Records a new stakeout atomically: its info, then each of its finds. */
@DomainService
class EcologyRecordStakeoutTransaction extends Transaction<Stakeout> {

    private final LogRepository.StakeoutInfoRepository infos;
    private final LogRepository.StakeoutFindRepository finds;

    EcologyRecordStakeoutTransaction(LogRepository.StakeoutInfoRepository infos,
                                     LogRepository.StakeoutFindRepository finds) {
        this.infos = Objects.requireNonNull(infos, "infos");
        this.finds = Objects.requireNonNull(finds, "finds");
    }

    @Override
    protected void doExecute(Stakeout stakeout) {
        infos.insert(stakeout.info());
        stakeout.finds().forEach(finds::insert);
    }
}
