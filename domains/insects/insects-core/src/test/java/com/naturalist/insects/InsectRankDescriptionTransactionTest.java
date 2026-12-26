package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectRankDescriptionTransactionTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectRankDescriptionTransaction transaction;

    /** {@code execute} refuses this aggregate first, so the hook is called directly: its own check must hold alone. */
    @Test
    void doExecute_withNoRank_isRefusedUnderTheSpeciesName() {
        DescribedInsectRank noRank = new DescribedInsectRank(null, null, null, null, List.of("buzzes"));

        assertThatThrownBy(() -> transaction.doExecute(noRank)).isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("InsectRankDescriptionTransaction.doExecute.species")).hasSize(1);
    }
}
