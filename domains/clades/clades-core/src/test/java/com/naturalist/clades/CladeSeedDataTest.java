package com.naturalist.clades;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Pages;
import com.naturalist.ddd.NamedValues;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * The seed obeys the rules every write is held to: each clade, saved again over itself, is accepted. That covers
 * one bookmark per EOL node, nested-or-disjoint lower sets, a reference for every between-rungs clade, and every
 * reference naming a library citation.
 */
class CladeSeedDataTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    CladeQuery query;

    @Wired
    CladeCommand command;

    @Test
    void everySeedClade_passesTheCommandsRules() {
        List<CladeInfo> seed = Pages.stream(100, query.infos()::findPage).toList();
        assertThat(seed).hasSize(32);

        for (CladeInfo info : seed) {
            Clade clade = query.getByName(info.name()).orElseThrow();
            assertThatCode(() -> command.save(clade)).as(NamedValues.value(clade.name())).doesNotThrowAnyException();
        }
        assertThat(Pages.stream(100, query.references()::findPage).toList()).hasSize(10);
    }
}
