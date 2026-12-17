package com.naturalist.ecology.journal;

/**
 * Thrown inside {@link EcologyRecordKeptIdentificationTransaction} when the request a kept answer settles is no longer
 * waiting (its naturalist discarded it while the model worked), so the transaction writes nothing. Counted at ERROR where
 * it is thrown, as every throw out of a transaction is; the worker, which catches it, counts the request at INFO.
 */
final class PendingIdentificationGoneException extends RuntimeException {

    PendingIdentificationGoneException() {
        super("The identification request is no longer waiting.");
    }
}
