package com.naturalist.data;

import com.naturalist.data.ForeignKeyConstraintTest.Child;
import com.naturalist.data.ForeignKeyConstraintTest.ChildSource;
import com.naturalist.data.ForeignKeyConstraintTest.Parent;
import com.naturalist.data.ForeignKeyConstraintTest.ParentSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Threads that share a {@link NaturalistDatabase}, as an app test and the app's background worker do, see one
 * source per class and every row written to it. Each race is run {@link #ROUNDS} times on an emptied database,
 * since one round can pass by luck.
 */
class NaturalistDatabaseConcurrencyTest {

    private static final int ROUNDS = 200;
    private static final int ROWS = 50;

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void threadsAskingFirstForTheSameSourceGetOneInstance() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            nte.clear();

            List<ParentSource> sources = race(List.of(
                    () -> nte.getNamed(ParentSource.class),
                    () -> nte.getNamed(ParentSource.class)));

            assertThat(sources.getFirst()).isSameAs(sources.getLast());
        }
    }

    @Test
    void rowsInsertedWhileOthersInsertAndReadAreAllKept() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            nte.clear();
            nte.getNamed(ParentSource.class).insert(new Parent("alpha"));

            race(List.of(
                    () -> insertChildren("a"),
                    () -> insertChildren("b"),
                    () -> readChildren()));

            assertThat(nte.getNamed(ChildSource.class).entityStream()).hasSize(2 * ROWS);
        }
    }

    private int insertChildren(String prefix) {
        for (int row = 0; row < ROWS; row++) {
            nte.getNamed(ChildSource.class).insert(new Child(prefix + row, "alpha"));
        }
        return ROWS;
    }

    private int readChildren() {
        int read = 0;
        for (int row = 0; row < ROWS; row++) {
            read = nte.getNamed(ChildSource.class).entityStream().toList().size();
        }
        return read;
    }

    /** Runs {@code tasks} at once, a thread each, and answers their results; a failed or stuck task fails the test. */
    private static <T> List<T> race(List<Callable<T>> tasks) throws Exception {
        CyclicBarrier start = new CyclicBarrier(tasks.size());
        ExecutorService threads = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<T>> running = new ArrayList<>();
            for (Callable<T> task : tasks) {
                running.add(threads.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> result : running) {
                results.add(result.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            threads.shutdownNow();
        }
    }
}
