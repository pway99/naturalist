package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A charged answer whose settle fails: the worker counts the failure and goes on, and the request is never identified,
 * and charged, a second time by the same worker. The worker is built here over the in-memory repository, with its
 * {@code settle} made to throw while {@link #settleFailure} is set (a repository is a domain service, never a fake).
 */
class EcologyIdentificationWorkerChargedSettleTest {

    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");
    private static final String PENDING_SPACE = "identification-pending";

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Nullable
    RuntimeException settleFailure;
    @Fake
    Catalog catalog = EcologyTestCatalog.create();
    ImageStore store = new FilesystemImageStore(newImageRoot(), Resilience.noOp());
    @Fake
    ImageStore imageStore = store;
    EcologyScriptedIdentificationCommand identification = new EcologyScriptedIdentificationCommand();
    @Fake
    IdentificationCommand identificationCommand = identification;
    @Wired
    JournalRepository.PendingIdentificationRepository repository;
    @Wired
    EcologyPendingIdentifications pendingIdentifications;
    @Wired
    EcologySightingCommandImpl sightingCommand;

    @Test
    void unplaceable_settleFails_isCounted_andTheInterruptIsCleared() {
        identification.refuse(new IdentificationRefused(IdentificationRefused.Reason.UNPLACEABLE, null, null));
        identification.during(() -> Thread.currentThread().interrupt());
        PendingIdentification request = waiting();
        settleFailure = new IllegalStateException("The database is down.");

        try (EcologyIdentificationWorker worker = worker()) {
            worker.work(request.id());
        }

        assertThat(Thread.interrupted()).as("cleared before the settle, not restored").isFalse();
        assertThat(identification.calls()).isEqualTo(1);
        assertThat(nte.counts().checks("EcologyIdentificationWorker.work.requestSettle"))
                .filteredOn(count -> "swallowed".equals(count.handling())
                        && "IllegalStateException".equals(count.exception()))
                .hasSize(1);
        assertThat(nte.counts().checks("EcologyIdentificationWorker.workWithPermit.requestWork")).isEmpty();
    }

    @Test
    void unplaceable_isSettledNotKept_andTheInterruptIsCleared() {
        identification.refuse(new IdentificationRefused(IdentificationRefused.Reason.UNPLACEABLE, null, null));
        identification.during(() -> Thread.currentThread().interrupt());
        PendingIdentification request = waiting();

        try (EcologyIdentificationWorker worker = worker()) {
            worker.work(request.id());
        }

        assertThat(Thread.interrupted()).isFalse();
        assertThat(repository.getByName(request.id()).orElseThrow().status())
                .isEqualTo(PendingIdentification.Status.NOT_KEPT);
    }

    private EcologyIdentificationWorker worker() {
        return new EcologyIdentificationWorker(DomainEvents.immediate(), settleFailing(repository),
                pendingIdentifications, sightingCommand, identification, store);
    }

    private PendingIdentification waiting() {
        FileName photo = store.store(PENDING_SPACE, ImageUpload.of(ImageFixtures.decodableJpeg()));
        PendingIdentification request = new PendingIdentification(PendingIdentificationId.create(),
                TestEcologyIdentifiers.Naturalists.Patrick.name, List.of(), List.of(), WHEN, null, null, null, null,
                "the bee", null, null, null, null, photo, PendingIdentification.Status.WAITING, WHEN, null, null,
                null);
        repository.insert(request);
        return request;
    }

    /** The repository with {@code settle} throwing {@link #settleFailure} while it is set; every other call delegates. */
    private JournalRepository.PendingIdentificationRepository settleFailing(
            JournalRepository.PendingIdentificationRepository delegate) {
        InvocationHandler handler = (proxy, method, arguments) -> {
            if ("settle".equals(method.getName()) && settleFailure != null) {
                throw settleFailure;
            }
            try {
                return method.invoke(delegate, arguments);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
        return (JournalRepository.PendingIdentificationRepository) Proxy.newProxyInstance(
                JournalRepository.PendingIdentificationRepository.class.getClassLoader(),
                new Class<?>[]{JournalRepository.PendingIdentificationRepository.class}, handler);
    }

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-identification-worker-charged");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
