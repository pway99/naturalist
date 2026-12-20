package com.naturalist.challenge;

import com.naturalist.observability.Observer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The shared stand-in for the human-verification service, for every test: no test writes its own. It passes every
 * submission until a test sets another verdict ({@link #answer}), and keeps every submission for the test to read
 * ({@link #submissions}). As the port's implementations do, it refuses an invalid submission.
 *
 * <p>A test whose Spring context, and so this mock, outlives one test method starts each with {@link #reset}.
 *
 * <p>This module is on the running app's classpath, so the class carries no stereotype: it is a bean only where a test
 * declares it.
 */
public final class ChallengeVerifierMock implements ChallengeVerifier {
    private static final Observer observer = Observer.forClass(ChallengeVerifierMock.class);

    private final List<ChallengeSubmission> submissions = new CopyOnWriteArrayList<>();
    private volatile ChallengeVerdict verdict = ChallengeVerdict.passed();

    /** Answers every submission from now on with {@code verdict}. */
    public ChallengeVerifierMock answer(ChallengeVerdict verdict) {
        observer.arguments("answer", i -> i
                .valueObject(verdict, "verdict"))
                .throwWhenInvalid();
        this.verdict = verdict;
        return this;
    }

    /** Every submission received, oldest first. */
    public List<ChallengeSubmission> submissions() {
        return List.copyOf(submissions);
    }

    /** Forgets the submissions and passes every later one again. */
    public void reset() {
        submissions.clear();
        verdict = ChallengeVerdict.passed();
    }

    @Override
    public ChallengeVerdict verify(ChallengeSubmission submission) {
        observer.arguments("verify", i -> i
                .valueObject(submission, "submission"))
                .throwWhenInvalid();
        submissions.add(submission);
        return verdict;
    }
}
