package com.naturalist.zone.console;

import com.naturalist.account.AccountName;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.naturalist.EcologicalStage;
import com.naturalist.naturalist.Naturalist;
import com.naturalist.naturalist.NaturalistEntityCollections.NaturalistCollection;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.naturalist.NaturalistQuery;
import com.naturalist.naturalist.NaturalistRole;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The two naturalists the zone console tests name, with their public handles. No naturalists test context exists
 * for console tests, so the controller's owner handles come from here.
 */
final class FakeNaturalistQuery implements NaturalistQuery {

    static final Naturalist PATRICK = new Naturalist(NaturalistName.of("patrick-way"),
            AccountName.of("acct-018f3a2e9b71"), "Patrick Way", "Patrick", "Way", NaturalistRole.CARETAKER,
            EcologicalStage.NATURALIST, null);
    static final Naturalist DELIA = new Naturalist(NaturalistName.of("delia-durrell"),
            AccountName.of("acct-018f3a2ec4d2"), "Delia Durrell", "Delia", "Durrell", NaturalistRole.TEACHER,
            EcologicalStage.PRACTITIONER, null);

    private static final List<Naturalist> ALL = List.of(PATRICK, DELIA);

    @Override
    public Optional<Naturalist> byAccount(AccountName account) {
        return ALL.stream().filter(each -> each.account().equals(account)).findFirst();
    }

    @Override
    public Optional<Naturalist> getByName(NaturalistName name) {
        return ALL.stream().filter(each -> each.name().equals(name)).findFirst();
    }

    @Override
    public NaturalistCollection findByNameSet(Set<NaturalistName> nameSet) {
        return NaturalistCollection.of(ALL.stream().filter(each -> nameSet.contains(each.name())).toList());
    }

    @Override
    public Page<Naturalist> findPage(PageRequest pageRequest) {
        return new Page<>(ALL, pageRequest.pageNumber(), pageRequest.pageSize(), 0, false);
    }
}
