package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** What the seed catalogue must hold as a whole, which no one source can check of itself. */
class InsectsSeedDataTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    /** The clues join EOL's records to the catalogue by page, so a rank without one can match none of them. */
    @Test
    void everyRankHasAnEolPage() {
        List<String> without = new ArrayList<>();
        without.addAll(withoutAPage(nte.getNamed(InsectOrderTestEntitySource.class).entityStream(),
                InsectOrderInfo::name, InsectOrderInfo::eolPage));
        without.addAll(withoutAPage(nte.getNamed(InsectFamilyTestEntitySource.class).entityStream(),
                InsectFamilyInfo::name, InsectFamilyInfo::eolPage));
        without.addAll(withoutAPage(nte.getNamed(InsectGenusTestEntitySource.class).entityStream(),
                InsectGenusInfo::name, InsectGenusInfo::eolPage));
        without.addAll(withoutAPage(nte.getNamed(InsectSpeciesTestEntitySource.class).entityStream(),
                InsectSpeciesInfo::name, InsectSpeciesInfo::eolPage));

        assertThat(without).as("catalogued ranks without an EOL page").isEmpty();
    }

    private static <RANK> List<String> withoutAPage(Stream<RANK> ranks, Function<RANK, EntityName> name,
                                                    Function<RANK, EolPageId> page) {
        return ranks.filter(rank -> page.apply(rank) == null)
                .map(rank -> NamedValues.value(name.apply(rank)))
                .toList();
    }
}
