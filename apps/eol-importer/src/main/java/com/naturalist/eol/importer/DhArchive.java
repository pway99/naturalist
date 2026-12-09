package com.naturalist.eol.importer;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A Dynamic Hierarchy release on local disk: the {@code .zip} as Zenodo publishes it, whose {@code taxon.tsv} may sit
 * in any directory inside it, or a directory it was extracted to, holding {@code taxon.tsv} at any depth. Nothing is
 * downloaded here: the archive is fetched by hand and its md5 checked against the Zenodo record.
 */
public final class DhArchive implements Closeable {

    static final String TAXA = "taxon.tsv";

    private static final Observer observer = Observer.forClass(DhArchive.class);

    private final Path path;
    private final @Nullable ZipFile zip;
    private final @Nullable ZipEntry zipEntry;
    private final @Nullable Path taxaFile;

    private DhArchive(Path path, @Nullable ZipFile zip, @Nullable ZipEntry zipEntry, @Nullable Path taxaFile) {
        this.path = path;
        this.zip = zip;
        this.zipEntry = zipEntry;
        this.taxaFile = taxaFile;
    }

    /** Opens {@code path}, a zip or a directory; refuses one that holds no {@value #TAXA}. */
    public static DhArchive open(Path path) {
        MethodObserver methodObserver = observer.forMethod("open");
        methodObserver.arguments(i -> i
                .notNull(path, "path"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .isTrue(Files.exists(path), "pathExists"))
                .throwWhenInvalid();
        if (Files.isDirectory(path)) {
            Path found = findTaxaFile(path, methodObserver);
            methodObserver.state(s -> s.notNull(found, "taxaFileInDirectory")).throwWhenInvalid();
            return new DhArchive(path, null, null, found);
        }
        ZipFile zip;
        try {
            zip = new ZipFile(path.toFile(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            methodObserver.noticeError("zipOpen", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot open " + path + " as a zip", e);
        }
        ZipEntry entry = findTaxaEntry(zip);
        if (entry == null) {
            closeQuietly(zip, methodObserver);
        }
        methodObserver.state(s -> s.notNull(entry, "taxaEntryInZip")).throwWhenInvalid();
        return new DhArchive(path, zip, entry, null);
    }

    private static @Nullable Path findTaxaFile(Path directory, MethodObserver methodObserver) {
        try (Stream<Path> files = Files.walk(directory)) {
            List<Path> found = files.filter(file -> TAXA.equals(String.valueOf(file.getFileName())))
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.comparingInt(Path::getNameCount).thenComparing(Comparator.naturalOrder()))
                    .toList();
            return found.isEmpty() ? null : found.get(0);
        } catch (IOException e) {
            methodObserver.noticeError("directoryWalk", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read the directory " + directory, e);
        }
    }

    private static @Nullable ZipEntry findTaxaEntry(ZipFile zip) {
        ZipEntry best = null;
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName();
            boolean taxa = !entry.isDirectory() && (name.equals(TAXA) || name.endsWith("/" + TAXA));
            if (taxa && (best == null || name.length() < best.getName().length())) {
                best = entry;
            }
        }
        return best;
    }

    private static void closeQuietly(ZipFile zip, MethodObserver methodObserver) {
        try {
            zip.close();
        } catch (IOException e) {
            methodObserver.noticeError("zipClose", e, Handling.SWALLOWED);
        }
    }

    /**
     * The lowercase hex md5 of the archive as published: the zip's bytes, or, for an extracted directory, the bytes
     * of its {@value #TAXA}. Read in a stream, never held.
     */
    public String md5() {
        MethodObserver methodObserver = observer.forMethod("md5");
        Path digested = zip != null ? path : taxaFile;
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            methodObserver.noticeError("digestCreate", e, Handling.WRAPPED);
            throw new IllegalStateException("This JVM has no MD5 digest", e);
        }
        try (InputStream in = new DigestInputStream(Files.newInputStream(digested), digest)) {
            byte[] buffer = new byte[1 << 16];
            while (in.read(buffer) >= 0) {
                // the digest reads as it goes
            }
        } catch (IOException e) {
            methodObserver.noticeError("fileRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read " + digested, e);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /** A fresh UTF-8 reader of {@value #TAXA}, header first; the caller closes it. */
    public BufferedReader taxa() {
        try {
            InputStream in = zip != null ? zip.getInputStream(zipEntry) : Files.newInputStream(taxaFile);
            return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1 << 16);
        } catch (IOException e) {
            observer.noticeError("taxa", "fileOpen", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read " + TAXA + " in " + path, e);
        }
    }

    @Override
    public void close() throws IOException {
        if (zip != null) {
            zip.close();
        }
    }
}
