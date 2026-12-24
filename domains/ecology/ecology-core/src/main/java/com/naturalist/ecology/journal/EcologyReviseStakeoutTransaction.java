package com.naturalist.ecology.journal;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;


/**
 * Stores a corrected stakeout atomically: its info is updated and its finds replaced wholesale (every stored find of
 * the stakeout removed, then each of the corrected ones inserted).
 */
@DomainService
class EcologyReviseStakeoutTransaction extends Transaction<Stakeout> {

    private final JournalRepository.StakeoutInfoRepository infos;
    private final JournalRepository.StakeoutFindRepository finds;

    EcologyReviseStakeoutTransaction(JournalRepository.StakeoutInfoRepository infos,
                                     JournalRepository.StakeoutFindRepository finds) {
        this.infos = infos;
        this.finds = finds;
    }

    @Override
    protected void doExecute(Stakeout stakeout) {
        infos.update(stakeout.info());
        finds.deleteByStakeout(stakeout.info().id());
        stakeout.finds().forEach(finds::insert);
    }
}
