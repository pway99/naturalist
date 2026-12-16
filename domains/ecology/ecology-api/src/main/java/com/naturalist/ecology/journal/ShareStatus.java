package com.naturalist.ecology.journal;

/**
 * Where a journal photo's share stands: submitted for review, shared on the organism's public page after a reviewer
 * approved it, or returned by the reviewer with a note. A photo with no share is private.
 */
public enum ShareStatus {
    SUBMITTED,
    SHARED,
    RETURNED
}
