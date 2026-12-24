package com.naturalist.ecology.journal;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;


/** Records a new stakeout atomically: its info, then each of its finds. */
@DomainService
class EcologyRecordStakeoutTransaction extends Transaction<Stakeout> {

    private final JournalRepository.StakeoutInfoRepository infos;
    private final JournalRepository.StakeoutFindRepository finds;

    EcologyRecordStakeoutTransaction(JournalRepository.StakeoutInfoRepository infos,
                                     JournalRepository.StakeoutFindRepository finds) {
        this.infos = infos;
        this.finds = finds;
    }

    @Override
    protected void doExecute(Stakeout stakeout) {
        infos.insert(stakeout.info());
        stakeout.finds().forEach(finds::insert);
    }
}
