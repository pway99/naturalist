package com.naturalist.ecology.journal;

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
    private @Nullable Keep lastKeep;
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

    /** The keep mode of the last call, or null before the first. */
    public @Nullable Keep lastKeep() {
        return lastKeep;
    }

    @Override
    public IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                          String target, @Nullable String notes, @Nullable GridCell area, Keep keep) {
        calls++;
        lastKeep = keep;
        if (refusal != null) {
            throw refusal;
        }
        if (outcome == null) {
            throw new IllegalStateException("no identification outcome was scripted");
        }
        return outcome;
    }
}
