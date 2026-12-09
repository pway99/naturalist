package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Natural key of an EOL term: {@code t-} and the first 20 hexadecimal characters of the SHA-256 of its URI. A URI
 * cannot be a slug; the {@link EolTermUri} stays the reference everything uses, and this name is the term's stable
 * repository key.
 */
public final class EolTermName extends EntityName {

    private static final int HASH_CHARS = 20;
    private static final Observer observer = Observer.forClass(EolTermName.class);

    private EolTermName(String value) {
        super(value);
    }

    public static EolTermName of(String slug) {
        return new EolTermName(slug);
    }

    /** The name of the term at {@code uri}; the same URI always gives the same name. */
    public static EolTermName forUri(EolTermUri uri) {
        MethodObserver methodObserver = observer.forMethod("forUri");
        methodObserver.arguments(i -> i
                .namedValue(uri, "uri"))
                .throwWhenInvalid();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(NamedValues.value(uri).getBytes(StandardCharsets.UTF_8));
            return new EolTermName("t-" + HexFormat.of().formatHex(digest).substring(0, HASH_CHARS));
        } catch (NoSuchAlgorithmException e) {
            methodObserver.noticeError("digestSha256", e, Handling.WRAPPED);
            throw new IllegalStateException("SHA-256 is required but unavailable", e);
        }
    }

    @Override
    protected int maxLength() {
        return 24;
    }
}
