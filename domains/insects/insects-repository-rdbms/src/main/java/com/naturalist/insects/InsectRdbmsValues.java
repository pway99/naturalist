package com.naturalist.insects;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Permissive parses for the Dbos' mappings to the entity (J4, C1): a column the code cannot read
 * maps to null instead of throwing, so the entity built from it is invalid and its consumer
 * observes it. Each Dbo's own row observation names the bad column.
 */
final class InsectRdbmsValues {

    private static final Pattern UUID_TEXT = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private InsectRdbmsValues() {
    }

    /** The UUID the column holds, or null when it is null or not a UUID's canonical text. */
    static UUID uuidOrNull(String text) {
        return text != null && UUID_TEXT.matcher(text).matches() ? UUID.fromString(text) : null;
    }
}
