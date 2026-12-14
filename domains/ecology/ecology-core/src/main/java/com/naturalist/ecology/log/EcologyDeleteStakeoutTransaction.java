package com.naturalist.ecology.log;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Deletes a stakeout atomically: its finds first (the database refuses to delete a stakeout a find still belongs
 * to), then the info. The stories that link the stakeout lose the link with it, in the info repository (hard
 * reference, ON DELETE CASCADE; the mock rewrites them).
 */
@DomainService
class EcologyDeleteStakeoutTransaction extends Transaction<StakeoutRemoval> {

    private final LogRepository.StakeoutInfoRepository infos;
    private final LogRepository.StakeoutFindRepository finds;

    EcologyDeleteStakeoutTransaction(LogRepository.StakeoutInfoRepository infos,
                                     LogRepository.StakeoutFindRepository finds) {
        this.infos = Objects.requireNonNull(infos, "infos");
        this.finds = Objects.requireNonNull(finds, "finds");
    }

    @Override
    protected void doExecute(StakeoutRemoval removal) {
        finds.deleteByStakeout(removal.info().id());
        infos.delete(removal.info().id());
    }
}
