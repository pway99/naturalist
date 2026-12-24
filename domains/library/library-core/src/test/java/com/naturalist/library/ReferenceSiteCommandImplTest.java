package com.naturalist.library;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReferenceSiteCommandImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    LibraryCommand command;

    @Wired
    ReferenceSiteQuery query;

    @Test
    void add_listsTheHost() {
        ReferenceSite added = command.referenceSites().add(ReferenceSiteHost.of("bugguide.net"));

        assertThat(query.all().stream()).contains(added).hasSize(4);
    }

    @Test
    void add_rejectsNullAndAMalformedHost() {
        assertThatThrownBy(() -> command.referenceSites().add(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("host");
        assertThatThrownBy(() -> command.referenceSites().add(ReferenceSiteHost.of("https://bugguide.net")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("host");
    }

    @Test
    void add_aHostAlreadyListed_isRefused() {
        assertThatThrownBy(() -> command.referenceSites().add(ReferenceSiteHost.of("eol.org")))
                .isInstanceOf(ReferenceSiteListedException.class)
                .hasMessageContaining("hostNotListed");

        assertThat(query.all().stream()).hasSize(3);
    }

    @Test
    void remove_takesTheSiteOffTheList_andAnUnknownOneIsANoOp() {
        command.referenceSites().remove(TestLibraryIdentifiers.ReferenceSites.Eol);
        command.referenceSites().remove(TestLibraryIdentifiers.ReferenceSites.NotFound.id);

        assertThat(query.all().stream()).extracting(ReferenceSite::id).containsExactly(
                TestLibraryIdentifiers.ReferenceSites.INaturalist, TestLibraryIdentifiers.ReferenceSites.Wikipedia);
    }

    @Test
    void remove_rejectsNull() {
        assertThatThrownBy(() -> command.referenceSites().remove(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("id");
    }
}
