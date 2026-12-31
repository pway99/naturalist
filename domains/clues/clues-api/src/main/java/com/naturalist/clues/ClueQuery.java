package com.naturalist.clues;

import com.naturalist.catalog.GraphFocus;

/**
 * The clues of an organism: questions its interaction records can answer, for the catalogue pages where the links alone
 * leave nothing to find.
 */
public interface ClueQuery {

    /**
     * At most three clues for {@code focus}; none for an entry that is not a catalogued organism with an EOL page. The
     * same ones until the data changes. When the records cannot be read the answer has no clues and is not
     * {@link Clues#complete complete}; it never throws for that.
     *
     * @param focus the entry, by the name the relationship graph centres on it with
     */
    Clues around(GraphFocus focus);
}
