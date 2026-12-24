package com.naturalist.library;

/** Reads the sites a model's suggested reference page may point to. */
public interface ReferenceSiteQuery {

    /** Every site, by host. Input-bounded: the administrator keeps the list by hand. */
    ReferenceSiteCollection all();
}
