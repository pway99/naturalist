package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Pages;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Terms;
import org.junit.jupiter.api.Test;

import java.util.Set;

class EolTraitRepositoryMockTest implements EolTraitRepositoryTest {
    @Override
    public EolTraitRepository.TraitRepository repository() {
        return new EolTraitRepositoryMock(db);
    }

    /** The adapter's twin is in {@code EolTraitStorageIT}, which writes the rows in one statement. */
    @Test
    void partners_pastTheMost_keepsTheFirstOfEachSideAndPredicate() {
        EolTraitTestEntitySource source = db.getNamed(EolTraitTestEntitySource.class);
        for (int i = 1; i <= 2501; i++) {
            EolPageId other = EolPageId.of(String.valueOf(900000000 + i));
            source.insert(EolTraitRepositoryTest.interaction("R20-PK" + (900000000 + i), Pages.ApisMellifera,
                    Terms.HaveHost.uri, EolTraitValue.PageValue.of(other), null));
            source.insert(EolTraitRepositoryTest.interaction("R21-PK" + (900000000 + i), other,
                    Terms.HaveHost.uri, EolTraitValue.PageValue.of(Pages.ApisMellifera), null));
        }

        EolTraitRepositoryTest.assertTheMostOfEachSide(repository().partners(new EolPartnerSearch(Pages.ApisMellifera,
                Set.of(Terms.HaveHost.uri, Terms.VisitFlowersOf.uri), Set.of())));
    }
}
