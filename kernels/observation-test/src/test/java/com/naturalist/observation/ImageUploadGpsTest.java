package com.naturalist.observation;

import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.observation.test.ImageFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static com.naturalist.observation.test.ImageFixtures.app0Jfif;
import static com.naturalist.observation.test.ImageFixtures.app1Exif;
import static com.naturalist.observation.test.ImageFixtures.app1Xmp;
import static com.naturalist.observation.test.ImageFixtures.exif;
import static com.naturalist.observation.test.ImageFixtures.idat;
import static com.naturalist.observation.test.ImageFixtures.iend;
import static com.naturalist.observation.test.ImageFixtures.ihdr;
import static com.naturalist.observation.test.ImageFixtures.jpeg;
import static com.naturalist.observation.test.ImageFixtures.png;
import static com.naturalist.observation.test.ImageFixtures.tiff;
import static com.naturalist.observation.test.ImageFixtures.webp;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;

/**
 * {@link ImageUpload#gps()} over real bytes: the fixtures build each container the way a camera or
 * an encoder lays it out, in both byte orders, and the reader must find the fix or come back empty
 * without throwing.
 */
class ImageUploadGpsTest {


    private static final ImageUpload GPS_JPEG_AT_PORTLAND =
            ImageUpload.of(jpeg(app0Jfif(), app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68)));

    private static final ImageUpload PLAIN_JPEG = ImageUpload.of(jpeg(app0Jfif()));

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void jpeg_bigEndianExif_readsNorthWest() {
        Optional<Coordinates> fix = ImageUpload.of(jpeg(app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68))).gps();
        assertThat(fix).isPresent();
        assertThat(fix.get().latitude()).isCloseTo(45.52, within(1e-6));
        assertThat(fix.get().longitude()).isCloseTo(-122.68, within(1e-6));
    }

    @Test
    void jpeg_littleEndianExif_readsSouthEast() {
        Optional<Coordinates> fix = ImageUpload.of(jpeg(app1Exif(ByteOrder.LITTLE_ENDIAN, null, -33.87, 151.21))).gps();
        assertThat(fix).isPresent();
        assertThat(fix.get().latitude()).isCloseTo(-33.87, within(1e-6));
        assertThat(fix.get().longitude()).isCloseTo(151.21, within(1e-6));
    }

    @Test
    void jpeg_exifWithoutGpsIfd_isEmpty() {
        byte[] image = jpeg(app1Exif(ByteOrder.BIG_ENDIAN, 6, null, null));
        assertThat(ImageUpload.of(image).gps()).isEmpty();
        assertThat(ImageMetadataSegments.exifTiff(image).flatMap(ImageMetadataSegments::orientation))
                .contains(6);
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void jpeg_xmpOnly_isEmpty() {
        assertThat(ImageUpload.of(jpeg(app1Xmp())).gps()).isEmpty();
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void noImage_isEmpty_andObserved() {
        assertThat(ImageMetadataSegments.exifTiff(null)).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.exifTiff.image")).hasSize(1);
    }

    @Test
    void jpeg_truncatedApp1_isEmpty_andObserved() {
        byte[] whole = jpeg(app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68));
        byte[] truncated = Arrays.copyOf(whole, 40);
        assertThat(ImageUpload.of(truncated).gps()).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.exifTiff.wellFormed")).hasSize(1);
        assertThat(counts.violations("ImageMetadataSegments.next.withinBytes")).hasSize(1);
    }

    @Test
    void jpeg_garbageTiff_isEmpty() {
        byte[] garbage = new byte[64];
        new Random(42).nextBytes(garbage);
        byte[] payload = concat("Exif\0\0".getBytes(StandardCharsets.US_ASCII), garbage);
        byte[] app1 = concat(new byte[]{(byte) 0xFF, (byte) 0xE1, 0, (byte) (payload.length + 2)}, payload);
        assertThat(ImageUpload.of(jpeg(app1)).gps()).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.gps.tiffHeader")).hasSize(1);
    }

    @Test
    void hemisphereLetterThatIsNeither_isEmpty_andObserved() {
        byte[] tiff = tiff(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68);
        // GPS tag 1 (latitude ref), ASCII, two bytes, then the letter N.
        int letter = indexOf(tiff, new byte[]{0, 1, 0, 2, 0, 0, 0, 2, 'N'}) + 8;
        tiff[letter] = 'X';
        assertThat(ImageUpload.of(png(ihdr(), exif(tiff), idat(), iend())).gps()).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.gps.gpsTag")).hasSize(1);
    }

    @Test
    void coordinatesPastTheEnd_areEmpty_andObserved() {
        byte[] whole = tiff(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68);
        byte[] cut = Arrays.copyOf(whole, whole.length - 1);
        assertThat(ImageMetadataSegments.gps(cut)).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.gps.withinBytes")).hasSize(1);
    }

    @Test
    void orientationOfAnotherType_isEmpty_andNotObserved() {
        byte[] tiff = tiff(ByteOrder.BIG_ENDIAN, 6, null, null);
        // Orientation tag 0x0112, then its type: SHORT (3) becomes LONG (4).
        tiff[indexOf(tiff, new byte[]{0x01, 0x12, 0, 3}) + 3] = 4;
        assertThat(ImageMetadataSegments.orientation(tiff)).isEmpty();
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void tiffCutOrDamagedAnywhere_neverThrows() {
        for (ByteOrder order : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
            for (byte[] damaged : damagedCopies(tiff(order, 6, 45.52, -122.68))) {
                assertThatCode(() -> {
                    ImageMetadataSegments.gps(damaged);
                    ImageMetadataSegments.orientation(damaged);
                }).as(() -> HexFormat.of().formatHex(damaged)).doesNotThrowAnyException();
            }
        }
    }

    @Test
    void imageCutOrDamagedAnywhere_neverThrows_andKeepsNoLocationOnceStripped() {
        List<byte[]> images = List.of(
                jpeg(app0Jfif(), app1Exif(ByteOrder.LITTLE_ENDIAN, 6, 45.52, -122.68), app1Xmp()),
                png(ihdr(), exif(tiff(ByteOrder.BIG_ENDIAN, 6, 45.52, -122.68)), idat(), iend()),
                webp(true, true));
        for (byte[] image : images) {
            for (byte[] damaged : damagedCopies(image)) {
                byte[] stripped = ImageMetadataSegments.withoutMetadata(damaged);
                assertThat(ImageMetadataSegments.exifTiff(stripped).flatMap(ImageMetadataSegments::gps))
                        .as(() -> HexFormat.of().formatHex(damaged)).isEmpty();
            }
        }
    }

    /** {@code whole} cut at every length, and with each byte in turn set to values that upset a length or an offset. */
    private static List<byte[]> damagedCopies(byte[] whole) {
        List<byte[]> copies = new ArrayList<>();
        for (int length = 0; length < whole.length; length++) copies.add(Arrays.copyOf(whole, length));
        for (int at = 0; at < whole.length; at++) {
            for (int value : new int[]{0x00, 0x01, 0x7F, 0x80, 0xFF}) {
                byte[] copy = whole.clone();
                copy[at] = (byte) value;
                copies.add(copy);
            }
        }
        return copies;
    }

    @Test
    void tiffCutShort_isEmpty_andObserved() {
        byte[] tiff = Arrays.copyOf(tiff(ByteOrder.BIG_ENDIAN, 6, 45.52, -122.68), 8);
        ImageUpload image = ImageUpload.of(png(ihdr(), exif(tiff), idat(), iend()));
        assertThat(image.gps()).isEmpty();
        assertThat(image.orientation()).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.gps.withinBytes")).hasSize(1);
        assertThat(counts.violations("ImageMetadataSegments.orientation.withinBytes")).hasSize(1);
    }

    @Test
    void tinyJpegFromTheSuites_isEmpty() {
        byte[] tiny = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        assertThat(ImageUpload.of(tiny).gps()).isEmpty();
    }

    @Test
    void png_eXIfChunk_reads() {
        byte[] image = png(ihdr(), exif(tiff(ByteOrder.LITTLE_ENDIAN, 1, 45.52, -122.68)), idat(), iend());
        Optional<Coordinates> fix = ImageUpload.of(image).gps();
        assertThat(fix).isPresent();
        assertThat(fix.get().latitude()).isCloseTo(45.52, within(1e-6));
        assertThat(fix.get().longitude()).isCloseTo(-122.68, within(1e-6));
    }

    @Test
    void png_eXIfChunkWithExifHeader_reads() {
        // Against the PNG spec, some writers keep the JPEG Exif header in front of the TIFF block.
        byte[] headed = concat("Exif\0\0".getBytes(StandardCharsets.US_ASCII),
                tiff(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68));
        Optional<Coordinates> fix = ImageUpload.of(png(ihdr(), exif(headed), idat(), iend())).gps();
        assertThat(fix).isPresent();
        assertThat(fix.get().latitude()).isCloseTo(45.52, within(1e-6));
        assertThat(fix.get().longitude()).isCloseTo(-122.68, within(1e-6));
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void webp_exifChunk_reads() {
        Optional<Coordinates> fix = ImageUpload.of(webp(true, true)).gps();
        assertThat(fix).isPresent();
        assertThat(fix.get().latitude()).isCloseTo(ImageFixtures.PORTLAND.latitude(), within(1e-6));
        assertThat(fix.get().longitude()).isCloseTo(ImageFixtures.PORTLAND.longitude(), within(1e-6));
        assertThat(ImageUpload.of(webp(false, true)).gps()).isEmpty();
    }

    @Test
    void noMetadata_isEmpty() {
        assertThat(PLAIN_JPEG.gps()).isEmpty();
        assertThat(ImageUpload.of(png(ihdr(), idat(), iend())).gps()).isEmpty();
        assertThat(ImageUpload.of(webp(false, false)).gps()).isEmpty();
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void fixOffTheGlobe_isEmpty_andObserved() {
        assertThat(ImageUpload.of(jpeg(app1Exif(ByteOrder.BIG_ENDIAN, null, 95.0, -122.68))).gps()).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.gps.fix.latitude")).hasSize(1);
    }

    @Test
    void zeroDenominator_isEmpty_andObserved() {
        byte[] tiff = tiff(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68);
        // The latitude's degrees rational is 45/1; zero its denominator.
        int degrees = indexOf(tiff, new byte[]{0, 0, 0, 45, 0, 0, 0, 1});
        tiff[degrees + 7] = 0;
        assertThat(ImageUpload.of(png(ihdr(), exif(tiff), idat(), iend())).gps()).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.gps.fix.latitude")).hasSize(1);
    }

    @Test
    void jpeg_zeroZeroFix_isNoFix() {
        assertThat(ImageUpload.of(jpeg(app1Exif(ByteOrder.BIG_ENDIAN, null, 0.0, 0.0))).gps()).isEmpty();
        assertThat(counts.violations("ImageMetadataSegments.gps.noFix")).hasSize(1);
        // The equator or the prime meridian alone is a real place.
        assertThat(ImageUpload.of(jpeg(app1Exif(ByteOrder.BIG_ENDIAN, null, 0.0, 9.19))).gps()).isPresent();
        assertThat(ImageUpload.of(jpeg(app1Exif(ByteOrder.LITTLE_ENDIAN, null, 51.48, 0.0))).gps()).isPresent();
        assertThat(counts.violations("ImageMetadataSegments.gps.noFix")).hasSize(1);
    }

    @Test
    void jpeg_fillBytesBeforeExif_reads() {
        byte[] fill = {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF};
        Optional<Coordinates> fix = ImageUpload.of(jpeg(app0Jfif(), fill, app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68))).gps();
        assertThat(fix).isPresent();
        assertThat(fix.get().latitude()).isCloseTo(45.52, within(1e-6));
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void jpeg_junkByteBeforeExif_reads_andObserved() {
        Optional<Coordinates> fix = ImageUpload.of(jpeg(app0Jfif(), new byte[]{0x00},
                app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68))).gps();
        assertThat(fix).isPresent();
        assertThat(fix.get().longitude()).isCloseTo(-122.68, within(1e-6));
        assertThat(counts.violations("ImageMetadataSegments.exifTiff.junk")).hasSize(1);
    }

    @Test
    void resolve_claimedWins() {
        assertThat(GridCell.resolve(GridCell.of(1000, -2000), GPS_JPEG_AT_PORTLAND))
                .isEqualTo(GridCell.of(1000, -2000));
    }

    @Test
    void resolve_nullClaim_readsExif() {
        assertThat(GridCell.resolve(null, GPS_JPEG_AT_PORTLAND)).isEqualTo(GridCell.of(1092, -2945));
    }

    @Test
    void resolve_nullClaim_noGps_isNull() {
        assertThat(GridCell.resolve(null, PLAIN_JPEG)).isNull();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            if (Arrays.equals(haystack, i, i + needle.length, needle, 0, needle.length)) return i;
        }
        throw new AssertionError("pattern not in fixture");
    }

    @Test
    void orientation_readsTheExifTag() {
        ImageUpload tagged = ImageUpload.of(jpeg(app0Jfif(), app1Exif(ByteOrder.BIG_ENDIAN, 6, null, null)));
        ImageUpload plain = ImageUpload.of(jpeg(app0Jfif()));

        assertThat(tagged.orientation()).contains(6);
        assertThat(plain.orientation()).isEmpty();
    }
}
