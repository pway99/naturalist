package com.naturalist.observation;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * Walks an upload's container block by block, reads the few Exif tags the app cares about, and
 * strips the rest. The Exif block is a TIFF structure wherever it lives: in a JPEG {@code APP1}
 * segment after the {@code Exif\0\0} header, in a PNG {@code eXIf} chunk, or in a WebP
 * {@code EXIF} chunk. Reading and stripping share one walk, {@link Blocks}, so they never
 * disagree about where a block starts, where it ends, or where the image does.
 *
 * <p>Every read is bounds-checked against the bytes actually present, so a truncated, corrupt or
 * hostile file never throws. A read that loses its footing comes back empty; a strip keeps what
 * it walked and decides about the rest by what the walk broke on (see {@link #withoutMetadata}).
 * A walk that broke is observed as a violation of {@code wellFormed} under the method here that
 * asked for it. Why it broke, or why a tag could not be read, is observed by the check that found it, under the
 * rule the bytes broke ({@code markerPresent}, {@code segmentLength}, {@code withinBytes}, {@code tiffHeader},
 * {@code gpsTag}); the bad bytes are the file's own, so it is a signal ({@code INFO}) and an empty answer, never an
 * exception. An image that simply carries no Exif, or Exif without the tag asked for, is empty and not observed.
 */
final class ImageMetadataSegments {

    private static final Observer observer = Observer.forClass(ImageMetadataSegments.class);

    private static final String APP0 = "FFE0";

    private static final String APP1 = "FFE1";

    private static final String APP13 = "FFED";

    private static final String COM = "FFFE";

    /**
     * The JPEG segments a strip drops: every {@code COM}, and every {@code APPn} but {@code APP0}
     * (JFIF), {@code APP2} (ICC profile) and {@code APP14} (Adobe colour transform), which a
     * decoder reads. The rest carry what a camera, an editor or a phone says about the picture:
     * Exif and XMP in {@code APP1}, JUMBF and C2PA content credentials (which can embed Exif
     * again) in {@code APP11}, maker text in {@code APP12}, IPTC in {@code APP13}, and others.
     */
    private static final Set<String> JPEG_METADATA = Set.of(APP1, "FFE3", "FFE4", "FFE5", "FFE6", "FFE7",
            "FFE8", "FFE9", "FFEA", "FFEB", "FFEC", APP13, "FFEF", COM);

    private static final String SOS = "FFDA";

    private static final String EOI = "FFD9";

    /** The entropy-coded data after a start-of-scan header, as one block. */
    private static final String SCAN = "scan";

    private static final byte[] EXIF_HEADER = {'E', 'x', 'i', 'f', 0, 0};

    private static final byte[] JPEG_SOI = {(byte) 0xFF, (byte) 0xD8};

    private static final byte[] RIFF = {'R', 'I', 'F', 'F'};

    private static final byte[] WEBP = {'W', 'E', 'B', 'P'};

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    /** The {@code VP8X} flag bits that announce an {@code EXIF} (bit 3) and an {@code XMP } (bit 2) chunk. */
    private static final int VP8X_EXIF_AND_XMP = 0b1100;

    /** A TIFF header's byte order mark and the number 42 in that order. */
    private static final byte[] TIFF_BIG_ENDIAN = {'M', 'M', 0, 42};

    private static final byte[] TIFF_LITTLE_ENDIAN = {'I', 'I', 42, 0};

    private static final int TAG_ORIENTATION = 0x0112;

    private static final int TAG_GPS_IFD = 0x8825;

    private static final int TYPE_ASCII = 2;

    private static final int TYPE_SHORT = 3;

    private static final int TYPE_RATIONAL = 5;

    private ImageMetadataSegments() {
    }

    /**
     * The TIFF payload of the image's Exif block: a JPEG Exif {@code APP1} before the first scan,
     * a PNG {@code eXIf} chunk or a WebP {@code EXIF} chunk. Empty for any other format and for an
     * image without one.
     */
    static Optional<byte[]> exifTiff(byte[] image) {
        MethodObserver methodObserver = observer.forMethod("exifTiff");
        if (methodObserver.arguments(i -> i.notNull(image, "image")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        Blocks blocks = Blocks.of(image);
        if (blocks == null) return Optional.empty();
        Optional<byte[]> tiff = Optional.empty();
        for (Block block; tiff.isEmpty() && (block = blocks.next()) != null; ) {
            if (block.type().equals(SOS)) break;
            tiff = blocks.exif(block);
        }
        junk(methodObserver, blocks);
        if (tiff.isPresent()) return tiff;
        if (blocks.stop() != null && blocks.stop().broke()) violation(methodObserver, "wellFormed");
        return Optional.empty();
    }

    /** The orientation tag ({@code 0x0112}) of IFD0, the value a viewer rotates the picture by. */
    static Optional<Integer> orientation(byte[] tiff) {
        MethodObserver methodObserver = observer.forMethod("orientation");
        if (methodObserver.arguments(i -> i.notNull(tiff, "tiff")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        Optional<Bytes> header = tiffBytes(methodObserver, tiff);
        if (header.isEmpty()) return Optional.empty();
        Bytes t = header.get();
        Optional<Long> found = find(methodObserver, t, t.u32(4), TAG_ORIENTATION);
        if (found.isEmpty()) return Optional.empty();
        long entry = found.get();
        if (!t.holds(methodObserver, entry, 4) || t.u16(entry + 2) != TYPE_SHORT) return Optional.empty();
        if (!t.holds(methodObserver, entry, 10)) return Optional.empty();
        return Optional.of(t.u16(entry + 8));
    }

    /**
     * The GPS fix: latitude from tags 1 ({@code N}/{@code S}) and 2, longitude from tags 3
     * ({@code E}/{@code W}) and 4, each three rationals of degrees, minutes and seconds. Empty when
     * IFD0 has no GPS IFD or the GPS IFD lacks either coordinate. A fix of exactly 0°, 0° is what
     * some firmware writes when it has no fix at all, so it is observed as {@code noFix} and
     * returned empty rather than placing the picture in the Gulf of Guinea. A fix that decodes to
     * no point on the globe, which is what a zero denominator or a corrupt rational gives, is
     * observed against the {@link Coordinates} invariants and returned empty, never handed on.
     */
    static Optional<Coordinates> gps(byte[] tiff) {
        MethodObserver methodObserver = observer.forMethod("gps");
        if (methodObserver.arguments(i -> i.notNull(tiff, "tiff")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        Optional<Bytes> header = tiffBytes(methodObserver, tiff);
        if (header.isEmpty()) return Optional.empty();
        Bytes t = header.get();
        Optional<Long> pointer = find(methodObserver, t, t.u32(4), TAG_GPS_IFD);
        if (pointer.isEmpty() || !t.holds(methodObserver, pointer.get() + 8, 4)) return Optional.empty();
        long gpsIfd = t.u32(pointer.get() + 8);
        Optional<Double> lat = coordinate(methodObserver, t, gpsIfd, 1, 'N', 'S');
        Optional<Double> lon = coordinate(methodObserver, t, gpsIfd, 3, 'E', 'W');
        if (lat.isEmpty() || lon.isEmpty()) return Optional.empty();
        if (lat.get() == 0.0 && lon.get() == 0.0) {
            violation(methodObserver, "noFix");
            return Optional.empty();
        }
        Coordinates fix = new Coordinates(lat.get(), lon.get());
        if (!methodObserver.observable(fix, "fix").observe(Level.INFO).violations().isEmpty()) return Optional.empty();
        return Optional.of(fix);
    }

    /**
     * The image with its metadata blocks removed and every other block copied byte for byte: a
     * JPEG keeps only {@code APP0} (JFIF), {@code APP2} (ICC) and {@code APP14} (Adobe) of its
     * {@code APPn} segments, losing {@code APP1} (Exif and XMP), {@code APP11} (JUMBF and C2PA),
     * {@code APP13} (IPTC) and every other one, and every {@code COM}, before the scan or after
     * it, while every codec segment (tables, frame and scan headers, restart interval) stays; a
     * PNG loses its {@code eXIf}, {@code tEXt}, {@code zTXt} and {@code iTXt} chunks; a WebP its
     * {@code EXIF} and {@code XMP } chunks, with the RIFF size and the {@code VP8X} flags brought
     * into line. A JPEG keeps its Exif orientation, rewritten as
     * {@link #orientationOnlyApp1} after the {@code APP0} segments that open the file, or straight
     * after {@code SOI} when none does; that is where a stripped image's own {@code APP1} sits, so
     * stripping it again changes nothing.
     *
     * <p>The image ends at its terminator: JPEG {@code EOI}, PNG {@code IEND}, the WebP RIFF
     * extent. Whatever follows, a phone's trailer or a motion photo's video, is dropped and
     * observed as {@code trailer}. Between JPEG segments, {@code FF} fill bytes are kept with the
     * segment they precede, and bytes that are not a marker at all are skipped to the next one,
     * the way a decoder resynchronises, dropped and observed as {@code junk}. When the walk breaks
     * on a block, it is observed as {@code wellFormed}; the rest of the image from that block on
     * is dropped when the block is a metadata type and copied as it stands otherwise, since
     * nothing says it is not image data.
     * So a strip can leave bytes that no longer sniff as an image, when the input was not really
     * one; the caller validates what comes back. Returns {@code image} itself when there was
     * nothing to remove, and for any other format.
     */
    static byte[] withoutMetadata(byte[] image) {
        MethodObserver methodObserver = observer.forMethod("withoutMetadata");
        if (methodObserver.arguments(i -> i.notNull(image, "image")).observe(Level.WARN).isNotValid()) {
            return image;
        }
        Blocks blocks = Blocks.of(image);
        if (blocks == null) return image;
        Format format = blocks.format();
        byte[] window = blocks.image();
        ByteArrayOutputStream leadingApp0 = new ByteArrayOutputStream();
        ByteArrayOutputStream kept = new ByteArrayOutputStream(window.length);
        boolean removed = false;
        boolean exifSeen = false;
        Optional<Integer> orientation = Optional.empty();
        int flagsAt = -1;
        for (Block block; (block = blocks.next()) != null; ) {
            if (format.metadata().contains(block.type())) {
                removed = true;
                Optional<byte[]> tiff = format == Format.JPEG && !exifSeen ? blocks.exif(block) : Optional.empty();
                if (tiff.isPresent()) {
                    exifSeen = true;
                    orientation = orientation(tiff.get());
                }
                continue;
            }
            if (block.type().equals(APP0) && kept.size() == 0) {
                block.copyTo(window, leadingApp0);
                continue;
            }
            if (block.type().equals("VP8X") && block.payloadEnd() > block.payload()) flagsAt = kept.size() + 8;
            block.copyTo(window, kept);
        }
        junk(methodObserver, blocks);
        boolean droppedRest = finish(blocks.stop(), window, image.length, format, kept, methodObserver);
        if (!removed && !droppedRest && !blocks.skippedJunk()) return image;

        ByteArrayOutputStream out = new ByteArrayOutputStream(window.length);
        out.write(window, 0, (int) blocks.start());
        out.writeBytes(leadingApp0.toByteArray());
        orientation.filter(o -> o >= 2 && o <= 8).map(ImageMetadataSegments::orientationOnlyApp1)
                .ifPresent(out::writeBytes);
        int keptAt = out.size();
        out.writeBytes(kept.toByteArray());
        byte[] stripped = out.toByteArray();
        if (format == Format.WEBP) {
            if (flagsAt >= 0) stripped[keptAt + flagsAt] &= (byte) ~VP8X_EXIF_AND_XMP;
            ByteBuffer.wrap(stripped).order(ByteOrder.LITTLE_ENDIAN).putInt(4, stripped.length - 8);
        }
        return stripped;
    }

    /**
     * Settles what follows the last block a strip walked: the rest of a broken image (copied, or
     * dropped when the walk broke on a metadata block) and any bytes past the image's end (always
     * dropped). True when something was dropped.
     */
    private static boolean finish(Stop stop, byte[] window, int length, Format format,
                                  ByteArrayOutputStream kept, MethodObserver methodObserver) {
        boolean dropped = false;
        int imageEnd = window.length;
        if (stop.broke()) {
            violation(methodObserver, "wellFormed");
            if (stop.brokenOn() != null && format.metadata().contains(stop.brokenOn())) dropped = true;
            else kept.write(window, (int) stop.at(), window.length - (int) stop.at());
        } else {
            imageEnd = (int) stop.at();
        }
        if (length > imageEnd) {
            violation(methodObserver, "trailer");
            dropped = true;
        }
        return dropped;
    }

    /**
     * The Exif {@code APP1} a stripped JPEG carries: the {@code Exif\0\0} header and a big-endian
     * TIFF block whose IFD0 holds one entry, the orientation, and links to no further IFD. Its
     * orientation reads back as {@code orientation}, which is what makes a second strip a no-op.
     */
    static byte[] orientationOnlyApp1(int orientation) {
        observer.arguments("orientationOnlyApp1", c -> c.inRange(orientation, 1, 8, "orientation"))
                .throwWhenInvalid();
        int tiffLength = 8 + 2 + 12 + 4;
        return ByteBuffer.allocate(4 + EXIF_HEADER.length + tiffLength).order(ByteOrder.BIG_ENDIAN)
                .put((byte) 0xFF).put((byte) 0xE1).putShort((short) (2 + EXIF_HEADER.length + tiffLength))
                .put(EXIF_HEADER)
                .put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(8)
                .putShort((short) 1)
                .putShort((short) TAG_ORIENTATION).putShort((short) TYPE_SHORT).putInt(1)
                .putShort((short) orientation).putShort((short) 0)
                .putInt(0)
                .array();
    }

    // ---- containers ---------------------------------------------------------------------------

    /** The three containers, each with the block types that carry metadata, which a strip drops. */
    private enum Format {
        JPEG(JPEG_METADATA),
        PNG(Set.of("eXIf", "tEXt", "zTXt", "iTXt")),
        WEBP(Set.of("EXIF", "XMP "));

        private final Set<String> metadata;

        Format(Set<String> metadata) {
            this.metadata = metadata;
        }

        Set<String> metadata() {
            return metadata;
        }
    }

    /**
     * One block of a container: a JPEG segment (its type the marker, {@code FFE1}) or the
     * entropy-coded data of a scan, a PNG chunk, a RIFF chunk. It spans {@code start} to
     * {@code end}, header, CRC and padding included; its payload is {@code payload} to
     * {@code payloadEnd}.
     */
    private record Block(String type, long start, long payload, long payloadEnd, long end) {

        private void copyTo(byte[] image, ByteArrayOutputStream out) {
            out.write(image, (int) start, (int) (end - start));
        }
    }

    /**
     * Where a walk ended: at the end of the image ({@code at} is one past its terminator, or the
     * end of the bytes), or broken at the block starting at {@code at}, whose type is
     * {@code brokenOn} when the walk read that far, else {@code null}.
     */
    private record Stop(long at, boolean broke, String brokenOn) {
    }

    /**
     * The blocks of one container in file order, as an iterator: {@link #next} hands out each block
     * once it is known to lie within the bytes, and {@code null} when the walk has ended, after
     * which {@link #stop} says how. The walk never throws.
     *
     * <ul>
     *   <li>JPEG, from offset 2: length-bearing segments; after each start-of-scan header, the
     *   entropy-coded data up to the next marker (stuffed {@code FF 00}, restart markers and fill
     *   bytes are part of it) as one {@link #SCAN} block; {@code EOI} ends the image. Before a
     *   marker, any number of {@code FF} fill bytes belong to the block the marker opens (T.81
     *   B.1.1.2); bytes that do not open a marker are skipped to the next {@code FF xx} with
     *   {@code xx} neither {@code 00} nor {@code FF}, as libjpeg does, and observed as
     *   {@code junk}, so whatever follows them is still walked. A restart marker or {@code TEM}
     *   between segments carries no length and is a block of its own, as a decoder skips it. A
     *   run of junk with no marker after it, a length below 2, a segment running past the bytes,
     *   or bytes ending before {@code EOI} other than inside a scan break the walk.</li>
     *   <li>PNG, after the signature: chunks (length, type, data, CRC) up to {@code IEND}, which
     *   ends the image; bytes ending before it break the walk.</li>
     *   <li>WebP, after the {@code WEBP} form type: chunks (four-character code, size, payload, a
     *   padding byte after an odd payload) to the RIFF extent, {@code 8 +} the RIFF size, which is
     *   where the image ends.</li>
     * </ul>
     */
    private static final class Blocks {

        private final Format format;

        private final Bytes b;

        private boolean skippedJunk;

        private final long start;

        private long pos;

        private boolean inScan;

        private String pending;

        private Stop stop;

        private Blocks(Format format, Bytes b, long start) {
            this.format = format;
            this.b = b;
            this.start = start;
            this.pos = start;
        }

        /**
         * The walk over {@code image}, or {@code null} when it is not a JPEG, PNG or WebP; what it
         * skips is answered by {@link #skippedJunk}, for the reader to count.
         */
        private static Blocks of(byte[] image) {
            Bytes bytes = new Bytes(image == null ? new byte[0] : image, ByteOrder.BIG_ENDIAN);
            if (bytes.startsWith(0, JPEG_SOI)) return new Blocks(Format.JPEG, bytes, JPEG_SOI.length);
            if (bytes.startsWith(0, PNG_SIGNATURE)) return new Blocks(Format.PNG, bytes, PNG_SIGNATURE.length);
            if (bytes.startsWith(0, RIFF) && bytes.startsWith(8, WEBP)) {
                Bytes le = bytes.withOrder(ByteOrder.LITTLE_ENDIAN);
                long extent = Math.max(12, Math.min(8 + le.u32(4), image.length));
                byte[] riff = extent < image.length ? Arrays.copyOf(image, (int) extent) : image;
                return new Blocks(Format.WEBP, new Bytes(riff, ByteOrder.LITTLE_ENDIAN), 12);
            }
            return null;
        }

        Format format() {
            return format;
        }

        /** The bytes the walk covers: the whole upload, or a WebP's RIFF extent. */
        byte[] image() {
            return b.data();
        }

        /** Where the first block starts: after {@code SOI}, the PNG signature or the RIFF header. */
        long start() {
            return start;
        }

        Stop stop() {
            return stop;
        }

        /** True when the walk skipped bytes that were neither a block nor fill: the strip drops them. */
        boolean skippedJunk() {
            return skippedJunk;
        }

        Block next() {
            if (stop != null) return null;
            MethodObserver methodObserver = observer.forMethod("next");
            return switch (format) {
                case JPEG -> nextJpeg(methodObserver);
                case PNG -> nextPng(methodObserver);
                case WEBP -> nextWebp(methodObserver);
            };
        }

        /** Ends the walk at the block it could not read; the check that found it has counted the rule it broke. */
        private Block broken() {
            stop = new Stop(pos, true, pending);
            return null;
        }

        /**
         * The TIFF block {@code block} carries, when it is the format's Exif block: an
         * {@code APP1} opening with {@code Exif\0\0}, an {@code eXIf} or an {@code EXIF} chunk.
         * Neither of the last two calls for the JPEG header, but some writers repeat it there; it
         * is skipped.
         */
        private Optional<byte[]> exif(Block block) {
            boolean headed = block.payloadEnd() - block.payload() >= EXIF_HEADER.length
                    && b.startsWith(block.payload(), EXIF_HEADER);
            long from = headed ? block.payload() + EXIF_HEADER.length : block.payload();
            boolean exif = switch (format) {
                case JPEG -> block.type().equals(APP1) && headed;
                case PNG -> block.type().equals("eXIf");
                case WEBP -> block.type().equals("EXIF");
            };
            return exif ? Optional.of(b.slice(from, block.payloadEnd())) : Optional.empty();
        }

        private Block nextJpeg(MethodObserver methodObserver) {
            if (inScan) {
                inScan = false;
                Block scan = bare(SCAN, scanEnd(pos));
                if (scan.end() == b.data().length) stop = new Stop(scan.end(), false, null);
                return scan;
            }
            pending = null;
            long at = pos;
            while (at + 1 < b.data().length && b.u8(at) == 0xFF && b.u8(at + 1) == 0xFF) at++;
            if (!b.holds(methodObserver, at, 2)) return broken();
            if (b.u8(at) != 0xFF || b.u8(at + 1) == 0x00) {
                long marker = nextMarker(at);
                if (broke(methodObserver, marker >= 0, "markerPresent")) return broken();
                skippedJunk = true;
                pos = marker;
                at = marker;
            }
            int code = b.u8(at + 1);
            pending = String.format("FF%02X", code);
            if (pending.equals(EOI)) {
                Block eoi = bare(EOI, at + 2);
                stop = new Stop(eoi.end(), false, null);
                return eoi;
            }
            if ((code >= 0xD0 && code <= 0xD7) || code == 0x01) return bare(pending, at + 2);
            if (!b.holds(methodObserver, at + 2, 2)) return broken();
            int length = b.u16(at + 2);
            if (broke(methodObserver, length >= 2, "segmentLength")) return broken();
            if (!b.holds(methodObserver, at + 4, length - 2)) return broken();
            Block segment = new Block(pending, pos, at + 4, at + 2 + length, at + 2 + length);
            pos = segment.end();
            inScan = pending.equals(SOS);
            return segment;
        }

        /**
         * Where the next marker starts at or after {@code from}: an {@code FF} followed by
         * neither {@code 00} nor {@code FF}, the last of a fill run. {@code -1} when none does.
         */
        private long nextMarker(long from) {
            byte[] d = b.data();
            for (long i = from; i + 1 < d.length; i++) {
                int next = d[(int) i + 1] & 0xFF;
                if ((d[(int) i] & 0xFF) == 0xFF && next != 0x00 && next != 0xFF) return i;
            }
            return -1;
        }

        /** The end of the entropy-coded data from {@code from}: the next marker, or the end of the bytes. */
        private long scanEnd(long from) {
            byte[] d = b.data();
            long i = from;
            while (i + 1 < d.length) {
                if ((d[(int) i] & 0xFF) != 0xFF) {
                    i++;
                    continue;
                }
                int next = d[(int) i + 1] & 0xFF;
                if (next == 0x00 || (next >= 0xD0 && next <= 0xD7)) i += 2;
                else if (next == 0xFF) i++;
                else return i;
            }
            return d.length;
        }

        private Block nextPng(MethodObserver methodObserver) {
            pending = null;
            if (!b.holds(methodObserver, pos, 8)) return broken();
            long length = b.u32(pos);
            pending = b.ascii(pos + 4, 4);
            if (!b.holds(methodObserver, pos + 8, length + 4)) return broken();
            Block chunk = new Block(pending, pos, pos + 8, pos + 8 + length, pos + 8 + length + 4);
            pos = chunk.end();
            if (pending.equals("IEND")) stop = new Stop(chunk.end(), false, null);
            return chunk;
        }

        private Block nextWebp(MethodObserver methodObserver) {
            if (pos >= b.data().length) {
                stop = new Stop(pos, false, null);
                return null;
            }
            pending = null;  // until the type is read, a break is on no known type
            if (!b.holds(methodObserver, pos, 4)) return broken();
            pending = b.ascii(pos, 4);
            if (!b.holds(methodObserver, pos + 4, 4)) return broken();
            long size = b.u32(pos + 4);
            if (!b.holds(methodObserver, pos + 8, size)) return broken();
            long end = Math.min(pos + 8 + size + (size & 1), b.data().length);
            Block chunk = new Block(pending, pos, pos + 8, pos + 8 + size, end);
            pos = end;
            return chunk;
        }

        /** A block without a length field, from here to {@code end}: a bare marker or a scan's data. */
        private Block bare(String type, long end) {
            Block block = new Block(type, pos, pos, end, end);
            pos = end;
            return block;
        }
    }

    // ---- TIFF ---------------------------------------------------------------------------------

    /**
     * The block in the byte order its header names, or empty when it does not open with a TIFF header. What it answers
     * holds the whole header, the offset of IFD0 at 4 included.
     */
    private static Optional<Bytes> tiffBytes(MethodObserver methodObserver, byte[] tiff) {
        Bytes b = new Bytes(tiff, ByteOrder.BIG_ENDIAN);
        boolean bigEndian = b.startsWith(0, TIFF_BIG_ENDIAN);
        if (broke(methodObserver, bigEndian || b.startsWith(0, TIFF_LITTLE_ENDIAN), "tiffHeader")
                || !b.holds(methodObserver, 0, 8)) {
            return Optional.empty();
        }
        return Optional.of(bigEndian ? b : b.withOrder(ByteOrder.LITTLE_ENDIAN));
    }

    /** The offset of the entry with {@code tag} in the IFD at {@code ifd}; empty when absent or past the bytes. */
    private static Optional<Long> find(MethodObserver methodObserver, Bytes t, long ifd, int tag) {
        if (!t.holds(methodObserver, ifd, 2)) return Optional.empty();
        int count = t.u16(ifd);
        for (int i = 0; i < count; i++) {
            long entry = ifd + 2 + 12L * i;
            if (!t.holds(methodObserver, entry, 2)) return Optional.empty();
            if (t.u16(entry) == tag) return Optional.of(entry);
        }
        return Optional.empty();
    }

    /**
     * One coordinate from the GPS IFD: the hemisphere letter at {@code refTag} and the three
     * rationals at {@code refTag + 1}, negated for {@code negative}. Empty when either tag is
     * absent, and when it is broken: a letter that is neither hemisphere, a tag of the wrong type.
     */
    private static Optional<Double> coordinate(MethodObserver methodObserver, Bytes t, long gpsIfd, int refTag,
                                               char positive, char negative) {
        Optional<Long> foundRef = find(methodObserver, t, gpsIfd, refTag);
        if (foundRef.isEmpty()) return Optional.empty();
        Optional<Long> foundValue = find(methodObserver, t, gpsIfd, refTag + 1);
        if (foundValue.isEmpty()) return Optional.empty();
        long ref = foundRef.get();
        long value = foundValue.get();
        if (!t.holds(methodObserver, ref, 9) || !t.holds(methodObserver, value, 12)) return Optional.empty();
        int letter = t.u8(ref + 8);
        boolean aCoordinate = t.u16(ref + 2) == TYPE_ASCII && (letter == positive || letter == negative)
                && t.u16(value + 2) == TYPE_RATIONAL && t.u32(value + 4) >= 3;
        long at = t.u32(value + 8);
        if (broke(methodObserver, aCoordinate, "gpsTag") || !t.holds(methodObserver, at, 24)) return Optional.empty();
        double degrees = rational(t, at) + rational(t, at + 8) / 60.0 + rational(t, at + 16) / 3600.0;
        return Optional.of(letter == negative ? -degrees : degrees);
    }

    private static double rational(Bytes t, long at) {
        return (double) t.u32(at) / (double) t.u32(at + 4);
    }

    /** Bytes the walk skipped between blocks, counted once per walk however many runs there were. */
    private static void junk(MethodObserver methodObserver, Blocks blocks) {
        if (blocks.skippedJunk()) violation(methodObserver, "junk");
    }

    private static void violation(MethodObserver methodObserver, String name) {
        methodObserver.refused(name).observe(Level.INFO);
    }

    /** True when the file's bytes broke {@code rule}, which counts it. A rule that held costs a good photo nothing. */
    private static boolean broke(MethodObserver methodObserver, boolean held, String rule) {
        if (held) return false;
        violation(methodObserver, rule);
        return true;
    }

    // ---- reading ------------------------------------------------------------------------------

    /**
     * Unsigned reads in one byte order over an array; offsets are
     * {@code long} so a 32-bit offset from the file can never overflow. A read does not check that it
     * stays within the array: whoever reads asks {@link #holds} first.
     */
    private record Bytes(byte[] data, ByteOrder order) {

        Bytes withOrder(ByteOrder other) {
            return new Bytes(data, other);
        }

        /** Whether the bytes hold {@code count} of them at {@code at}; when they do not, it is counted. */
        private boolean holds(MethodObserver methodObserver, long at, long count) {
            return !broke(methodObserver, at >= 0 && count >= 0 && at + count <= data.length, "withinBytes");
        }

        private int u8(long at) {
            return data[(int) at] & 0xFF;
        }

        private int u16(long at) {
            int a = u8(at);
            int b = u8(at + 1);
            return order == ByteOrder.BIG_ENDIAN ? (a << 8) | b : (b << 8) | a;
        }

        private long u32(long at) {
            long hi = u16(at);
            long lo = u16(at + 2);
            return order == ByteOrder.BIG_ENDIAN ? (hi << 16) | lo : (lo << 16) | hi;
        }

        private boolean startsWith(long at, byte[] prefix) {
            if (at < 0 || at + prefix.length > data.length) return false;
            for (int i = 0; i < prefix.length; i++) {
                if (data[(int) at + i] != prefix[i]) return false;
            }
            return true;
        }

        private String ascii(long at, int count) {
            return new String(data, (int) at, count, StandardCharsets.US_ASCII);
        }

        private byte[] slice(long from, long to) {
            byte[] out = new byte[(int) (to - from)];
            System.arraycopy(data, (int) from, out, 0, out.length);
            return out;
        }
    }
}
