package com.naturalist.observation;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageUploadTest {
    private static final Observer observer = Observer.forClass(ImageUploadTest.class);

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    static final byte[] WEBP = {0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50, 0, 0, 0, 0};

    static final byte[] HEIC = {0, 0, 0, 0x18, 0x66, 0x74, 0x79, 0x70, 0x68, 0x65, 0x69, 0x63, 0, 0, 0, 0};

    @Test
    void jpeg_isValidWithMediaTypeAndExtension() {
        MethodObserver methodObserver = observer.forMethod("jpeg_isValidWithMediaTypeAndExtension");
        ImageUpload upload = ImageUpload.of(JPEG);
        InvariantObservation result = methodObserver.observable(upload, "upload");
        assertThat(result.violations()).isEmpty();
        assertThat(upload.mediaType()).isEqualTo("image/jpeg");
        assertThat(upload.extension()).isEqualTo(".jpg");
    }

    @Test
    void png_isValid() {
        MethodObserver methodObserver = observer.forMethod("png_isValid");
        ImageUpload upload = ImageUpload.of(PNG);
        InvariantObservation result = methodObserver.observable(upload, "upload");
        assertThat(result.violations()).isEmpty();
        assertThat(upload.mediaType()).isEqualTo("image/png");
        assertThat(upload.extension()).isEqualTo(".png");
    }

    @Test
    void webp_isValid() {
        MethodObserver methodObserver = observer.forMethod("webp_isValid");
        ImageUpload upload = ImageUpload.of(WEBP);
        InvariantObservation result = methodObserver.observable(upload, "upload");
        assertThat(result.violations()).isEmpty();
        assertThat(upload.mediaType()).isEqualTo("image/webp");
        assertThat(upload.extension()).isEqualTo(".webp");
    }

    @Test
    void heic_isInvalid_format() {
        MethodObserver methodObserver = observer.forMethod("heic_isInvalid_format");
        InvariantObservation result = methodObserver.observable(ImageUpload.of(HEIC), "upload");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).containsExactlyInAnyOrder(".upload.format");
    }

    @Test
    void oversize_isInvalid_size() {
        MethodObserver methodObserver = observer.forMethod("oversize_isInvalid_size");
        byte[] big = new byte[ImageUpload.MAX_BYTES + 1];
        System.arraycopy(JPEG, 0, big, 0, JPEG.length);
        InvariantObservation result = methodObserver.observable(ImageUpload.of(big), "upload");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).containsExactlyInAnyOrder(".upload.size");
    }

    @Test
    void tooShort_isInvalid_format() {
        MethodObserver methodObserver = observer.forMethod("tooShort_isInvalid_format");
        byte[] shortBytes = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        InvariantObservation result = methodObserver.observable(ImageUpload.of(shortBytes), "upload");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).containsExactlyInAnyOrder(".upload.format");
    }

    @Test
    void equality_isByContent() {
        assertThat(ImageUpload.of(JPEG)).isEqualTo(ImageUpload.of(JPEG.clone()));
        assertThat(ImageUpload.of(JPEG).hashCode()).isEqualTo(ImageUpload.of(JPEG.clone()).hashCode());
    }

    @Test
    void equality_differsByContent() {
        assertThat(ImageUpload.of(JPEG)).isNotEqualTo(ImageUpload.of(PNG));
    }

    @Test
    void of_nullNeverThrows() {
        MethodObserver methodObserver = observer.forMethod("of_nullNeverThrows");
        ImageUpload upload = ImageUpload.of(null);
        assertThat(upload.mediaType()).isNull();
        InvariantObservation result = methodObserver.observable(upload, "upload");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).contains(".upload.format");
    }

    @Test
    void isValid_trueForEverySupportedFormat() {
        assertThat(ImageUpload.of(JPEG).isValid()).isTrue();
        assertThat(ImageUpload.of(PNG).isValid()).isTrue();
        assertThat(ImageUpload.of(WEBP).isValid()).isTrue();
    }

    @Test
    void isValid_falseWhenAnInvariantFails() {
        byte[] big = new byte[ImageUpload.MAX_BYTES + 1];
        System.arraycopy(JPEG, 0, big, 0, JPEG.length);
        assertThat(ImageUpload.of(HEIC).isValid()).isFalse();
        assertThat(ImageUpload.of(big).isValid()).isFalse();
        assertThat(ImageUpload.of(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}).isValid()).isFalse();
        assertThat(ImageUpload.of(null).isValid()).isFalse();
    }

    @Test
    void isSameFormatAs_aMissingUpload_isRefused() {
        assertThatThrownBy(() -> ImageUpload.of(new byte[0]).isSameFormatAs(null))
                .isInstanceOf(InvariantViolationException.class);
    }
}
