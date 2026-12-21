package com.naturalist.console.eol;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.insects.InsectOrderInfo;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A kind's candidates are the well-formed ranks of a page without an EOL page; what is wrong is counted here. */
class RankKindTest {

    private static final InsectOrderName HYMENOPTERA = InsectOrderName.of("hymenoptera");

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final RankKind<InsectOrderInfo> orders = new RankKind<>("insectOrder", request -> null,
            InsectOrderInfo::eolPage, order -> new EolProposedLineage("Animalia", "Insecta", null, null, null, null),
            (order, page) -> {
            });

    @Test
    void candidates_aRankThatFailsItsInvariants_isCountedUnderItsKindAndLeftOut() {
        InsectOrderInfo stored = nte.get(InsectQuery.class).orders().getByName(HYMENOPTERA).orElseThrow()
                .withEolPage(null);
        InsectOrderInfo broken = stored.withDescription(null);

        List<EolPageBackfill.Candidate> candidates = orders.candidates(new Page<>(List.of(broken, stored), 0, 10, 0,
                false));

        assertThat(candidates).extracting(EolPageBackfill.Candidate::rank).containsExactly(HYMENOPTERA);
        assertThat(nte.counts().violationsUnder("RankKind.candidates.insectOrder")).isNotEmpty()
                .extracting(ObserverCount::level).containsOnly("warn");
    }

    @Test
    void candidates_withoutAPage_isRefused() {
        assertThatThrownBy(() -> orders.candidates(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("RankKind.candidates.read")).hasSize(1);
    }
}
