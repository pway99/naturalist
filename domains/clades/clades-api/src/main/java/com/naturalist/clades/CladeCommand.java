package com.naturalist.clades;

/**
 * Writes {@link Clade}s: the one way a clade comes into being or changes, by us now and by users later. A clade is
 * written whole, its {@link CladeInfo} and its {@link CladeReference}s in one transaction; there is no entity-level
 * write, since writing an info alone could leave a between-rungs clade without a reference.
 * <p>
 * Beyond the aggregate's own invariants, every write refuses, by throwing, a clade that would break a rule spanning
 * clades or domains:
 * <ul>
 *   <li>one bookmark per EOL node ({@code uniqueBookmark});</li>
 *   <li>two between-rungs clades under the same upper node gather disjoint lower sets, or one gathers all of the
 *   other's ({@code nestedOrDisjoint}), and never the very same set ({@code distinctPlacement});</li>
 *   <li>every reference names a citation the library holds ({@code referencesKnown}).</li>
 * </ul>
 */
public interface CladeCommand {

    /**
     * Inserts {@code clade}, or replaces the stored one of the same name: its info is overwritten, references it no
     * longer has are deleted, and new ones inserted. A reference whose citation is already stored keeps its stored id.
     */
    void save(Clade clade);
}
