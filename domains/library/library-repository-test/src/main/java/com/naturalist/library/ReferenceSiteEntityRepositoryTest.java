package com.naturalist.library;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

interface ReferenceSiteEntityRepositoryTest extends EntityRepositoryTest<ReferenceSiteId, ReferenceSite> {

    Observer observer = Observer.forClass(ReferenceSiteEntityRepositoryTest.class);

    @Override
    ReferenceSiteRepository repository();

    @Override
    default TestEntitySource<ReferenceSiteId, ReferenceSite> source() {
        return db.getNamed(ReferenceSiteTestEntitySource.class);
    }

    /** Three sites are seeded, so a page of one still spans several pages. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default ReferenceSiteId notFoundName() {
        return TestLibraryIdentifiers.ReferenceSites.NotFound.id;
    }

    @Override
    default List<ReferenceSiteId> knownEntityNames() {
        return List.of(TestLibraryIdentifiers.ReferenceSites.Eol, TestLibraryIdentifiers.ReferenceSites.INaturalist);
    }

    @Override
    default ReferenceSite newEntity() {
        return ReferenceSite.of(ReferenceSiteHost.of("new-site.example"));
    }

    @Override
    default ReferenceSite ghostEntity() {
        return ReferenceSite.of(ReferenceSiteHost.of("ghost-site.example"));
    }

    @Override
    default ReferenceSite modifiedEntity(ReferenceSite original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return original.withHost(ReferenceSiteHost.of("modified-site.example"));
    }

    // =========================================================================
    // getAll
    // =========================================================================

    @Test
    default void getAll_returnsEverySite_byHost() {
        assertThat(repository().getAll()).extracting(site -> NamedValues.value(site.host()))
                .containsExactly("eol.org", "inaturalist.org", "wikipedia.org");
    }

    // =========================================================================
    // one site per host
    // =========================================================================

    @Test
    default void insert_aHostAlreadyListed_isRefused() {
        assertThatThrownBy(() -> repository().insert(ReferenceSite.of(ReferenceSiteHost.of("EOL.org"))))
                .isInstanceOf(UniqueConstraintException.class);
    }

    @Test
    default void save_aHostAlreadyListed_keepsTheOneSite() {
        ReferenceSite saved = repository().save(ReferenceSite.of(ReferenceSiteHost.of("eol.org")));

        assertThat(saved.id()).isEqualTo(TestLibraryIdentifiers.ReferenceSites.Eol);
        assertThat(repository().getAll()).hasSize(3);
    }

    // =========================================================================
    // delete
    // =========================================================================

    @Test
    default void delete_rejectsNull() {
        assertThatThrownBy(() -> repository().delete(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("id");
    }

    @Test
    default void delete_unknownId_isANoOp() {
        repository().delete(notFoundName());

        assertThat(repository().getAll()).hasSize(3);
    }

    @Test
    default void delete_removesTheOneSite() {
        repository().delete(TestLibraryIdentifiers.ReferenceSites.Eol);

        assertThat(repository().getAll()).extracting(site -> NamedValues.value(site.host()))
                .containsExactly("inaturalist.org", "wikipedia.org");
    }
}
