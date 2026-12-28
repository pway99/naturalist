package com.naturalist.authority.eol;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The EOL provider contract shared by all EOL clients (mock + real):
 * the {@code eol} {@link AuthoritySource} and EOL's deep-link URL
 * pattern. EOL knowledge stays here, out of the kernel.
 */
public final class Eol {

    public static final AuthoritySource SOURCE =
            new AuthoritySource("eol", "Encyclopedia of Life");

    private static final Observer observer = Observer.forClass(Eol.class);

    private static final Pattern PAGE_LINK = Pattern.compile("https://eol\\.org/pages/(\\d+)/?");

    public static WebAddress deepLink(EolPageId id) {
        observer.arguments("deepLink", i -> i
                .namedValue(id, "id"))
                .throwWhenInvalid();
        return WebAddress.of("https://eol.org/pages/" + NamedValues.value(id));
    }

    /**
     * The page id an eol.org page link names, as {@link #deepLink} writes it: {@code https://eol.org/pages/} and
     * digits. Any other link (another host, another path, an id that is not a number) names none, and is empty; so
     * is a missing or malformed address, which is counted at WARN.
     */
    public static Optional<EolPageId> pageIdOf(@Nullable WebAddress address) {
        if (observer.arguments("pageIdOf", i -> i
                .namedValue(address, "address"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        Matcher page = PAGE_LINK.matcher(NamedValues.value(address));
        return page.matches() ? Optional.of(EolPageId.of(page.group(1))) : Optional.empty();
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
        observer.arguments("citation", i -> i
                .namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return new OnlineSource(
                name,
                new AuthorityReference(SOURCE, deepLink(pageId)),
                title, author, year, lastModified);
    }

    private Eol() {
    }
}