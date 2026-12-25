package com.naturalist.library;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Level;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The sites a model's suggested reference page may point to. */
public final class ReferenceSiteCollection extends BehavioralCollection<ReferenceSite> {

    /**
     * An {@code https} address on the standard port, with its host. The host's own characters are the only ones allowed
     * before the path, so an address a browser could read as another host (a user name before {@code @}, a backslash)
     * matches nothing.
     */
    private static final Pattern HTTPS_ADDRESS = Pattern.compile("https://([a-z0-9.-]+)(?::443)?(?:[/?#]\\S*)?");

    ReferenceSiteCollection(Collection<ReferenceSite> sites) {
        super(sites);
    }

    public static ReferenceSiteCollection of(Collection<ReferenceSite> sites) {
        return new ReferenceSiteCollection(sites);
    }

    public static ReferenceSiteCollection empty() {
        return new ReferenceSiteCollection(List.of());
    }

    /**
     * Whether {@code address} is an {@code https} page of one of these sites or of a subdomain of one. An address that is
     * missing or malformed is not, and with no site listed none is. A site that breaks its own rules allows nothing.
     */
    public boolean allows(@Nullable WebAddress address) {
        // no address is an answer, not a fault; a malformed one is counted, and neither is allowed
        if (observer().arguments("allows", i -> i
                .whenNotNull(address, c -> c.webAddress(address, "address")))
                .observe(Level.WARN)
                .isNotValid() || address == null) {
            return false;
        }
        Matcher https = HTTPS_ADDRESS.matcher(NamedValues.value(address).toLowerCase(Locale.ROOT));
        return https.matches() && stream()
                .map(ReferenceSite::host)
                .anyMatch(host -> host != null && host.isValid() && host.covers(https.group(1)));
    }
}
