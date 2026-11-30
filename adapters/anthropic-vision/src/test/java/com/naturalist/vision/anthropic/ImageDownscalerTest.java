package com.naturalist.vision.anthropic;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.vision.UnreadableImageException;
import com.sun.management.ThreadMXBean;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link ImageDownscaler#fit} bounds what one identification ships to the vendor: a decodable
 * image larger than {@link ImageDownscaler#MAX_EDGE} on its longest edge is re-encoded as a
 * JPEG at that edge; a small image that decodes (WebP too) passes through as the same array; bytes
 * no reader recognises, a declared pixel bomb and bytes the decoder rejects are counted and refused,
 * so they never reach the model.
 */
class ImageDownscalerTest {

    @Test
    void largePng_isDownscaledToTheLongestEdge_asJpeg() throws IOException {
        ImageDownscaler.Sized sized = ImageDownscaler.fit(png(4000, 3000, BufferedImage.TYPE_INT_RGB), "image/png");
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(sized.bytes()));
        assertThat(sized.mediaType()).isEqualTo("image/jpeg");
        assertThat(out.getWidth()).isEqualTo(1568);
        assertThat(out.getHeight()).isEqualTo(1176);
        assertThat(sized.bytes()).startsWith((byte) 0xFF, (byte) 0xD8);
    }

    @Test
    void portrait_isScaledOnItsLongestEdge() throws IOException {
        ImageDownscaler.Sized sized = ImageDownscaler.fit(png(1000, 4000, BufferedImage.TYPE_INT_RGB), "image/png");
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(sized.bytes()));
        assertThat(out.getHeight()).isEqualTo(1568);
        assertThat(out.getWidth()).isEqualTo(392);
    }

    @Test
    void argbPng_isFlattenedToJpeg() throws IOException {
        ImageDownscaler.Sized sized = ImageDownscaler.fit(png(3000, 3000, BufferedImage.TYPE_INT_ARGB), "image/png");
        assertThat(sized.mediaType()).isEqualTo("image/jpeg");
        assertThat(ImageIO.read(new ByteArrayInputStream(sized.bytes())).getWidth()).isEqualTo(1568);
    }

    @Test
    void smallJpeg_passesThroughUnchanged() throws IOException {
        byte[] jpeg = jpeg(800, 600);
        ImageDownscaler.Sized sized = ImageDownscaler.fit(jpeg, "image/jpeg");
        assertThat(sized.bytes()).isSameAs(jpeg);
        assertThat(sized.mediaType()).isEqualTo("image/jpeg");
    }

    @Test
    void exactlyTheLimit_passesThroughUnchanged() throws IOException {
        byte[] jpeg = jpeg(1568, 1000);
        assertThat(ImageDownscaler.fit(jpeg, "image/jpeg").bytes()).isSameAs(jpeg);
    }

    /** WebP decodes through the TwelveMonkeys plug-in on the runtime classpath; a small one goes as uploaded. */
    @Test
    void smallWebp_passesThroughUnchanged() {
        byte[] webp = ImageFixtures.webp(false, false);
        ImageDownscaler.Sized sized = ImageDownscaler.fit(webp, "image/webp");
        assertThat(sized.bytes()).isSameAs(webp);
        assertThat(sized.mediaType()).isEqualTo("image/webp");
    }

    /**
     * A WebP container with no image chunk in it: the WebP plug-in does not take it as WebP, so no reader recognises
     * the bytes, and they are refused (counted as {@code readerAvailable}) rather than sent.
     */
    @Test
    void webpContainerWithNoImage_isCountedAndRefused() {
        byte[] webp = new byte[64];
        System.arraycopy("RIFF".getBytes(US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(US_ASCII), 0, webp, 8, 4);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> ImageDownscaler.fit(webp, "image/webp"))
                    .isExactlyInstanceOf(UnreadableImageException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }
        assertThat(refusals(meters, "readerAvailable")).isEqualTo(1.0);
    }

    /** Bytes no {@code ImageReader} recognises never reach the model: refused, counted as {@code readerAvailable}. */
    @Test
    void bytesNoReaderRecognises_areCountedAndRefused() {
        byte[] unknown = "not an image at all, just text".getBytes(US_ASCII);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> ImageDownscaler.fit(unknown, "image/jpeg"))
                    .isExactlyInstanceOf(UnreadableImageException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }
        assertThat(refusals(meters, "readerAvailable")).isEqualTo(1.0);
        assertThat(meters.find("naturalist.invariant.check").tag("name", "ImageDownscaler.fit.imageDecode").counter())
                .as("no decode was tried, so none failed").isNull();
    }

    /**
     * A small image whose header reads but whose body is corrupt is decoded too, so it is refused rather than sent:
     * {@code fit} no longer decodes only the images it scales.
     */
    @Test
    void smallImageWithACorruptBody_isCountedAndRefused() {
        byte[] corrupt = ImageFixtures.corruptBodyPng();
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> ImageDownscaler.fit(corrupt, "image/png"))
                    .isExactlyInstanceOf(UnreadableImageException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }
        assertThat(decodeFailures(meters)).isEqualTo(1.0);
    }

    @Test
    void undecodableJpeg_isCountedAndRefused() {
        byte[] broken = new byte[64];
        broken[0] = (byte) 0xFF;
        broken[1] = (byte) 0xD8;
        broken[2] = (byte) 0xFF;
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> ImageDownscaler.fit(broken, "image/jpeg"))
                    .isExactlyInstanceOf(UnreadableImageException.class)
                    .hasCauseInstanceOf(IOException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }

        Counter decode = meters.find("naturalist.invariant.check")
                .tag("name", "ImageDownscaler.fit.imageDecode")
                .tag("kind", "caught")
                .tag("handling", "wrapped")
                .tag("level", Level.ERROR.tagValue())
                .counter();
        assertThat(decode).as("decode failure count").isNotNull();
        assertThat(decode.count()).as("decode failure count").isEqualTo(1.0);
    }

    /** A missing image or media type is refused with a count before any decode is tried. */
    @Test
    void missingBytesOrBlankMediaType_isCountedAndRefused() {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> ImageDownscaler.fit(null, "image/jpeg"))
                    .isInstanceOf(InvariantViolationException.class)
                    .hasMessageContaining("[ImageDownscaler.fit.bytes]");
            assertThatThrownBy(() -> ImageDownscaler.fit(new byte[]{1}, " "))
                    .isInstanceOf(InvariantViolationException.class)
                    .hasMessageContaining("[ImageDownscaler.fit.mediaType]");
        } finally {
            Metrics.removeRegistry(meters);
        }

        for (String name : List.of("bytes", "mediaType")) {
            Counter counter = meters.find("naturalist.invariant.check")
                    .tag("name", "ImageDownscaler.fit." + name)
                    .tag("kind", "argument")
                    .tag("level", Level.ERROR.tagValue())
                    .tag("outcome", "violated")
                    .counter();
            assertThat(counter).as(name).isNotNull();
            assertThat(counter.count()).as(name).isEqualTo(1.0);
        }
    }

    /**
     * A decompression bomb: a few hundred bytes whose header declares 20000 x 20000 pixels.
     * Decoding it would allocate a 400 MB raster before the missing pixel data is noticed;
     * {@code fit} reads the header only, sees the declared size is past
     * {@link ImageDownscaler#MAX_PIXELS}, and refuses it, counted as {@code pixels}.
     */
    @Test
    void pngDeclaringHugeDimensions_isCountedAndRefused_withoutAllocatingItsRaster() throws IOException {
        byte[] bomb = pngHeaderOnly(20_000, 20_000);
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().threadId();
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        long allocated;
        try {
            long before = threads.getThreadAllocatedBytes(thread);
            assertThatThrownBy(() -> ImageDownscaler.fit(bomb, "image/png"))
                    .isExactlyInstanceOf(UnreadableImageException.class);
            allocated = threads.getThreadAllocatedBytes(thread) - before;
        } finally {
            Metrics.removeRegistry(meters);
        }

        assertThat(allocated).as("bytes allocated while fitting the bomb").isLessThan(64L * 1024 * 1024);
        assertThat(refusals(meters, "pixels")).isEqualTo(1.0);
    }

    /** A large image just under {@link ImageDownscaler#MAX_PIXELS} is still decoded and scaled. */
    @Test
    void largeImageUnderThePixelCap_isStillDownscaled() throws IOException {
        ImageDownscaler.Sized sized = ImageDownscaler.fit(jpeg(8000, 6000), "image/jpeg");
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(sized.bytes()));
        assertThat(out.getWidth()).isEqualTo(1568);
        assertThat(out.getHeight()).isEqualTo(1176);
    }

    /** The {@code imageDecode} failures {@code fit} noticed: caught, wrapped, at ERROR. */
    private static double decodeFailures(SimpleMeterRegistry meters) {
        Counter decode = meters.find("naturalist.invariant.check")
                .tag("name", "ImageDownscaler.fit.imageDecode")
                .tag("kind", "caught")
                .tag("handling", "wrapped")
                .tag("level", Level.ERROR.tagValue())
                .counter();
        assertThat(decode).as("decode failure count").isNotNull();
        return decode.count();
    }

    /** The refusals of an unreadable photo {@code fit} observed under {@code check}: state, violated, at WARN. */
    private static double refusals(SimpleMeterRegistry meters, String check) {
        Counter refused = meters.find("naturalist.invariant.check")
                .tag("name", "ImageDownscaler.fit." + check)
                .tag("kind", "state")
                .tag("outcome", "violated")
                .tag("level", Level.WARN.tagValue())
                .counter();
        assertThat(refused).as(check).isNotNull();
        return refused.count();
    }

    private static byte[] png(int width, int height, int type) throws IOException {
        return encode(render(width, height, type), "png");
    }

    private static byte[] jpeg(int width, int height) throws IOException {
        return encode(render(width, height, BufferedImage.TYPE_INT_RGB), "jpeg");
    }

    private static BufferedImage render(int width, int height, int type) {
        BufferedImage image = new BufferedImage(width, height, type);
        Graphics2D g = image.createGraphics();
        try {
            g.setPaint(new GradientPaint(0, 0, Color.GREEN, width, height, Color.BLUE));
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, format, out)) {
            throw new IOException("no ImageIO writer for " + format);
        }
        return out.toByteArray();
    }

    /** A valid 8-bit greyscale PNG header declaring {@code width x height}, with one row of pixels. */
    private static byte[] pngHeaderOnly(int width, int height) throws IOException {
        byte[] ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height)
                .put((byte) 8).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0).array();
        ByteArrayOutputStream deflated = new ByteArrayOutputStream();
        try (DeflaterOutputStream z = new DeflaterOutputStream(deflated)) {
            z.write(new byte[width + 1]);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        chunk(out, "IHDR", ihdr);
        chunk(out, "IDAT", deflated.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        byte[] name = type.getBytes(US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        out.write(ByteBuffer.allocate(4).putInt(data.length).array());
        out.write(name);
        out.write(data);
        out.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }
}
