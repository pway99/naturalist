package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.identification.CorrectionLinks;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageUpload;
import com.naturalist.vision.ImageMetadata;
import org.jspecify.annotations.Nullable;

/**
 * An {@link IdentificationCommand} that answers what a test scripted and counts its calls: the journal's tests run no
 * model. Unscripted, a call fails, so a test that never meant to identify learns it did.
 */
public final class EcologyScriptedIdentificationCommand implements IdentificationCommand {

    private @Nullable IdentificationOutcome outcome;
    private @Nullable IdentificationRefused refusal;
    private @Nullable ImageMetadata lastMetadata;
    private @Nullable GridCell lastArea;
    private int calls;

    /** Every later call answers {@code answer}. */
    public void answer(IdentificationOutcome answer) {
        this.outcome = answer;
        this.refusal = null;
    }

    /** Every later call throws {@code refused}. */
    public void refuse(IdentificationRefused refused) {
        this.refusal = refused;
        this.outcome = null;
    }

    /** How many identifications were asked for. */
    public int calls() {
        return calls;
    }

    /** The photo's metadata the last call handed the model, or null before the first. */
    public @Nullable ImageMetadata lastMetadata() {
        return lastMetadata;
    }

    /** The grid cell the last call claimed, or null (also before the first). */
    public @Nullable GridCell lastArea() {
        return lastArea;
    }

    @Override
    public IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                          String target, @Nullable String notes, @Nullable GridCell area) {
        calls++;
        lastMetadata = metadata;
        lastArea = area;
        if (refusal != null) {
            throw refusal;
        }
        if (outcome == null) {
            throw new IllegalStateException("no identification outcome was scripted");
        }
        return outcome;
    }

    @Override
    public EntityRef catalogue(NaturalistName naturalist, CorrectionLinks links, boolean visionEntitled) {
        throw new IllegalStateException("no catalogue was scripted");
    }
}
