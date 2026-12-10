package com.naturalist.authority.eol;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * The EOL provider contract shared by all EOL clients (mock + real):
 * the {@code eol} {@link AuthoritySource} and EOL's deep-link URL
 * pattern. EOL knowledge stays here, out of the kernel.
 */
public final class Eol {

    public static final AuthoritySource SOURCE =
            new AuthoritySource("eol", "Encyclopedia of Life");

    private static final Observer observer = Observer.forClass(Eol.class);

    public static WebAddress deepLink(EolPageId id) {
        observer.arguments("deepLink", i -> i
                .namedValue(id, "id"))
                .throwWhenInvalid();
        return WebAddress.of("https://eol.org/pages/" + NamedValues.value(id));
    }

    /** EOL's page for one trait record, by the record's {@code eol_pk} as EOL spells it. */
    public static WebAddress recordLink(String traitPk) {
        observer.arguments("recordLink", i -> i
                .notBlank(traitPk, "traitPk"))
                .throwWhenInvalid();
        return WebAddress.of("https://eol.org/records/" + traitPk);
    }

    public static OnlineSource citation(
            CitationName name,
            EolPageId pageId,
            String title,
            @Nullable String author,
            @Nullable Integer year,
            @Nullable Instant lastModified) {
        return new OnlineSource(
                name,
                new AuthorityReference(SOURCE, deepLink(pageId)),
                title, author, year, lastModified);
    }

    private Eol() {
    }
}