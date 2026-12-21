package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolTestContext;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Pages;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What a page of facts shows beside its facts, and the refusal of an entry it cannot read, counted here. */
class EolTaxonPagesTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private EolTestContext context;
    private EolTaxonPages pages;

    @BeforeEach
    void setUp() {
        context = EolTestContext.create(nte);
        pages = new EolTaxonPages(context.hierarchy(), context.traits());
    }

    /** Only the record and the page it is inherited from are read, so an entry without its attribution serves. */
    @Test
    void pages_readsThePagesTheEntriesLink_whateverTheirAttribution() {
        List<EolPageTraits.Entry> inherited = context.traits().pageTraits().forPage(Pages.DanausPlexippus).orElseThrow()
                .groups().stream()
                .flatMap(group -> group.first().stream())
                .filter(entry -> entry.inheritedFrom() != null)
                .map(entry -> new EolPageTraits.Entry(entry.trait(), entry.inheritedFrom(), null))
                .toList();

        assertThat(pages.pages(inherited)).containsKey(Pages.Endopterygota);
        assertThat(nte.counts().violationsUnder("EolTaxonPages.pages")).isEmpty();
    }

    @Test
    void terms_aMissingEntry_isRefusedUnderItsOwnName() {
        List<EolPageTraits.Entry> missing = Collections.singletonList(null);

        assertThatThrownBy(() -> pages.terms(missing)).isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EolTaxonPages.terms.entry")).hasSize(1);
    }

    @Test
    void pages_anEntryWithoutItsRecord_isRefusedUnderItsOwnName() {
        List<EolPageTraits.Entry> unread = List.of(new EolPageTraits.Entry(null, null, null));

        assertThatThrownBy(() -> pages.pages(unread)).isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EolTaxonPages.pages.entry.trait")).hasSize(1);
    }
}
