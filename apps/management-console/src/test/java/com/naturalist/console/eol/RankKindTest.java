package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolPageId;
import java.util.ArrayList;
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

    private final List<InsectOrderInfo> written = new ArrayList<>();

    private final RankKind<InsectOrderInfo> orders = new RankKind<>("insectOrder", request -> null,
            InsectOrderInfo::eolPage, order -> new EolProposedLineage("Animalia", "Insecta", null, null, null, null),
            InsectOrderInfo::withEolPage, written::add);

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

    @Test
    void write_storesTheRankWithItsPage() {
        InsectOrderInfo stored = hymenoptera();

        candidate(stored).write().accept(EolPageId.of("1"));

        assertThat(written).containsExactly(stored.withEolPage(EolPageId.of("1")));
    }

    @Test
    void write_aPageThatLeavesTheRankInvalid_isRefusedAndStoresNothing() {
        EolPageBackfill.Candidate candidate = candidate(hymenoptera());

        assertThatThrownBy(() -> candidate.write().accept(EolPageId.of("")))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(written).isEmpty();
    }

    private InsectOrderInfo hymenoptera() {
        return nte.get(InsectQuery.class).orders().getByName(HYMENOPTERA).orElseThrow().withEolPage(null);
    }

    private EolPageBackfill.Candidate candidate(InsectOrderInfo order) {
        return orders.candidates(new Page<>(List.of(order), 0, 10, 0, false)).getFirst();
    }

    @Test
    void read_withoutARequest_isRefused() {
        assertThatThrownBy(() -> orders.read(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("RankKind.read.request")).hasSize(1);
    }

    @Test
    void aKindMissingAPart_isNotBuilt() {
        assertThatThrownBy(() -> new RankKind<InsectOrderInfo>(" ", null, null, null, null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("RankKind.constructor.write")).hasSize(1);
    }
}
