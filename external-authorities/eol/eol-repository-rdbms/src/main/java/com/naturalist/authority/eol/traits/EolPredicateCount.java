package com.naturalist.authority.eol.traits;

/**
 * How many of a page's own records state one predicate, by the predicate's URI. A read holder only; {@code pageId} is
 * set by the batched read.
 */
final class EolPredicateCount {
    Long pageId;
    String uri;
    Integer records;
}
