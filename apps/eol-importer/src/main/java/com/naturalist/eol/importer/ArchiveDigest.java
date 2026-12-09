package com.naturalist.eol.importer;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * The md5 of a file as Zenodo publishes its checksums: lowercase hex, read in a stream and never held, so a
 * many-gigabyte archive costs time, not memory. Both the hierarchy's and the traits' {@code load} check it against
 * {@code --md5} before the database is touched.
 */
public final class ArchiveDigest {

    private static final Observer observer = Observer.forClass(ArchiveDigest.class);

    private ArchiveDigest() {
    }

    public static String md5(Path file) {
        MethodObserver methodObserver = observer.forMethod("md5");
        methodObserver.arguments(i -> i
                .notNull(file, "file"))
                .throwWhenInvalid();
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            methodObserver.noticeError("digestCreate", e, Handling.WRAPPED);
            throw new IllegalStateException("This JVM has no MD5 digest", e);
        }
        try (InputStream in = new DigestInputStream(Files.newInputStream(file), digest)) {
            byte[] buffer = new byte[1 << 16];
            while (in.read(buffer) >= 0) {
                // the digest reads as it goes
            }
        } catch (IOException e) {
            methodObserver.noticeError("fileRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read " + file, e);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
