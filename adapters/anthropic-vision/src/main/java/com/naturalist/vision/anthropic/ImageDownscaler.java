package com.naturalist.vision.anthropic;

import com.naturalist.observability.Handling;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.vision.UnreadableImageException;
import org.jspecify.annotations.Nullable;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Bounds the image one identification ships to the vendor (ADR-028, spend layer 5). The
 * vendor's effective maximum is {@value #MAX_EDGE}&nbsp;px on the longest edge; anything
 * larger is resized on their side and billed as if it were not, so sending it costs upload
 * time and nothing else.
 *
 * <p>Every image is decoded (JPEG, PNG and GIF through the JDK's own {@code ImageIO}; WebP through
 * the TwelveMonkeys {@code ImageIO} plug-in on the runtime classpath, which this class never names).
 * One whose longest edge exceeds {@link #MAX_EDGE} is scaled so that edge is exactly
 * {@link #MAX_EDGE}, flattened onto white (so an alpha channel survives as a JPEG) and re-encoded as
 * a JPEG at quality {@code 0.85}; one already within the limit passes through as the same array.
 * An image that cannot be read never reaches the model: it is refused with an
 * {@link UnreadableImageException}, counted as {@code readerAvailable} (no reader recognises the
 * bytes) or {@code pixels} (see below) at {@code WARN}, or as {@code imageDecode} when the reader
 * rejects the header or body. EXIF orientation is not applied (parked as PL-17).
 *
 * <p>Decoding is bounded by the header, not the upload size: a few kilobytes of PNG can declare
 * a raster of gigabytes. The declared dimensions are read first; past {@link #MAX_PIXELS} the
 * image is refused undecoded, and below it a large image is decoded with source subsampling, so the raster held is never much more
 * than twice {@link #MAX_EDGE} on its longest edge. The stream is cached in memory, never in a
 * temporary file.
 */
final class ImageDownscaler {

    /** The longest edge, in pixels, the vendor uses without resizing. */
    static final int MAX_EDGE = 1568;

    /** Past this many declared pixels an image is not decoded at all. */
    static final long MAX_PIXELS = 100_000_000L;

    private static final float JPEG_QUALITY = 0.85f;

    private static final Observer observer = Observer.forClass(ImageDownscaler.class);

    /** The bytes to send and the media type that describes them. */
    record Sized(byte[] bytes, String mediaType) {
    }

    private ImageDownscaler() {
    }

    /**
     * Fits {@code bytes} within {@link #MAX_EDGE}: the same array and media type when there is
     * nothing to do, or a newly encoded JPEG when the image was larger. Throws
     * {@link UnreadableImageException} (counted as {@code readerAvailable}, {@code pixels} or
     * {@code imageDecode}) when the bytes cannot be read, which a caller answers as a bad
     * photo, and {@link IllegalStateException} (counted as {@code imageEncode}) when the decoded
     * image cannot be re-encoded, a fault of ours.
     */
    static Sized fit(byte[] bytes, String mediaType) {
        MethodObserver methodObserver = observer.forMethod("fit");
        methodObserver.arguments(i -> i
                .notNull(bytes, "bytes")
                .notBlank(mediaType, "mediaType"))
                .throwWhenInvalid();
        Read read = read(methodObserver, bytes, mediaType);
        Long pixels = read == null ? null : read.pixels();
        // the photo's fault, decided before any decode: no reader recognises the bytes, or the header declares a raster
        // past the limit; refused so the bytes never reach the model
        InvariantObservation readable = methodObserver.state(i -> i
                .isTrue(read != null, "readerAvailable")
                .atMostOrNull(pixels, MAX_PIXELS, "pixels"))
                .observe(Level.WARN);
        if (readable.isNotValid()) {
            throw new UnreadableImageException("image cannot be read: " + mediaType);
        }
        if (Math.max(read.width(), read.height()) <= MAX_EDGE) {
            return new Sized(bytes, mediaType);
        }
        try {
            return new Sized(encodeJpeg(scale(read.image(), read.width(), read.height())), "image/jpeg");
        } catch (IOException | RuntimeException unencodable) {
            // the photo decoded; our own scaling or JPEG encoding failed, a fault rather than the photo's
            methodObserver.noticeError("imageEncode", unencodable, Handling.WRAPPED);
            throw new IllegalStateException("decoded image could not be re-encoded as JPEG", unencodable);
        }
    }

    /**
     * What one reader made of the bytes: the declared size and, when that size is within {@link #MAX_PIXELS}, the
     * decoded image (subsampled when its longest edge is past {@link #MAX_EDGE}); null when no reader recognises them.
     * A header or body the reader rejects is counted as {@code imageDecode} and refused here.
     */
    private static @Nullable Read read(MethodObserver methodObserver, byte[] bytes, String mediaType) {
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    // never decoded: fit refuses it on the declared size alone
                    return new Read(width, height, null);
                }
                // every image is decoded, the small ones too, so a body that does not decode is refused, not sent
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.max(width, height) / MAX_EDGE);
                param.setSourceSubsampling(step, step, 0, 0);
                return new Read(width, height, reader.read(0, param));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException undecodable) {
            // bytes the decoder rejects must never reach the model: counted, then refused as the photo's fault
            methodObserver.noticeError("imageDecode", undecodable, Handling.WRAPPED);
            throw new UnreadableImageException("image does not decode: " + mediaType, undecodable);
        }
    }

    /** The size a header declares, and the image decoded from it unless that size is past {@link #MAX_PIXELS}. */
    private record Read(Integer width, Integer height, @Nullable BufferedImage image) {

        long pixels() {
            return (long) width * height;
        }
    }

    /**
     * Scales {@code source} -- possibly already subsampled -- to the size a
     * {@code width x height} original takes with its longest edge at {@link #MAX_EDGE}.
     */
    private static BufferedImage scale(BufferedImage source, int width, int height) {
        double factor = (double) MAX_EDGE / Math.max(width, height);
        int scaledWidth = width >= height ? MAX_EDGE : Math.max(1, (int) Math.round(width * factor));
        int scaledHeight = height > width ? MAX_EDGE : Math.max(1, (int) Math.round(height * factor));

        BufferedImage scaled = new BufferedImage(scaledWidth, scaledHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scaled.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, scaledWidth, scaledHeight);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source, 0, 0, scaledWidth, scaledHeight, null);
        } finally {
            g.dispose();
        }
        return scaled;
    }

    private static byte[] encodeJpeg(BufferedImage image) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        // a JDK without a JPEG writer: counted here, and fit counts it as imageEncode and fails
        observer.state("encodeJpeg", i -> i.isTrue(writers.hasNext(), "jpegWriterAvailable")).throwWhenInvalid();
        ImageWriter writer = writers.next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
