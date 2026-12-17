package com.naturalist.ecology.journal;

/**
 * Thrown inside {@link EcologyRecordKeptIdentificationTransaction} when the request a kept answer settles is no longer
 * waiting (its naturalist discarded it while the model worked), so the transaction writes nothing. Counted at INFO where
 * it is thrown: it is the transaction's way out, not a failure.
 */
final class PendingIdentificationGoneException extends RuntimeException {

    PendingIdentificationGoneException() {
        super("The identification request is no longer waiting.");
    }
}
