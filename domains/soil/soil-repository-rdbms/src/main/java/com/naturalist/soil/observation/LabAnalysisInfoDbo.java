package com.naturalist.soil.observation;

import com.naturalist.garden.CropTypeName;
import com.naturalist.measurements.DepthInches;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.soil.SoilProfileName;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link LabAnalysisInfo} — a surrogate-UUID {@code Entity}. Its uuid
 * {@code id} travels as text with a {@code ::uuid} cast; {@code sampleDate} uses MyBatis's built-in
 * {@code LocalDate} handler. Both cross-entity references are SOFT slugs with no FK:
 * {@code soilProfileName} is a plain slug column, matching the domain's own no-FK contract.
 * <p>
 * The nullable {@link SamplingProtocol} value object flattens onto three columns
 * ({@code sampling_subsample_count}, {@code sampling_tool}, {@code sampling_compositing_method}),
 * present exactly when {@code sampling_tool} is non-null. {@code sampleDepth} is a nullable
 * {@link DepthInches} stored as its raw {@code BigDecimal}, round-tripping at its exact scale.
 */
@DboSchema(table = "lab_analysis_info", primaryKey = "id", entity = LabAnalysisInfo.class)
final class LabAnalysisInfoDbo implements Dbo {
    String id;
    String soilProfileName;
    String cropType;
    LocalDate sampleDate;
    String labId;
    String labSampleId;
    BigDecimal sampleDepthInches;         // nullable
    String notes;                         // nullable
    // SamplingProtocol (nullable group: present iff samplingTool non-null)
    Integer samplingSubsampleCount;       // nullable
    String samplingTool;                  // nullable
    String samplingCompositingMethod;     // nullable

    private static final Observer observer = Observer.forClass(LabAnalysisInfoDbo.class);

    static LabAnalysisInfoDbo from(LabAnalysisInfo analysis) {
        observer.arguments("from", i -> i
                .namedEntity(analysis, "analysis"))
                .throwWhenInvalid();
        LabAnalysisInfoDbo d = new LabAnalysisInfoDbo();
        d.id = NamedValues.value(analysis.id()).toString();
        d.soilProfileName = NamedValues.value(analysis.soilProfileName());
        d.cropType = NamedValues.value(analysis.cropType());
        d.sampleDate = analysis.sampleDate();
        d.labId = analysis.labId();
        d.labSampleId = analysis.labSampleId();
        d.sampleDepthInches = analysis.sampleDepth() == null ? null : NamedValues.value(analysis.sampleDepth());
        d.notes = analysis.notes();
        SamplingProtocol sp = analysis.samplingProtocol();
        if (sp != null) {
            d.samplingSubsampleCount = sp.subsampleCount();
            d.samplingTool = sp.tool().name();
            d.samplingCompositingMethod = sp.compositingMethod().name();
        }
        return d;
    }

    LabAnalysisInfo toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new LabAnalysisInfo(
                NamedValues.read(LabAnalysisId.class, id),
                SoilProfileName.of(soilProfileName),
                CropTypeName.of(cropType),
                sampleDate,
                labId,
                labSampleId,
                sampleDepthInches == null ? null : DepthInches.of(sampleDepthInches),
                samplingProtocol(),
                notes);
    }

    /**
     * The protocol the three sampling columns hold, or null when {@code samplingTool} is null (no protocol was
     * recorded). A group with no subsample count reads as a protocol with none, which its invariants refuse, so
     * the analysis stays invalid for its consumer rather than reading as one with no protocol.
     */
    private SamplingProtocol samplingProtocol() {
        if (samplingTool == null) {
            return null;
        }
        return new SamplingProtocol(
                samplingSubsampleCount,
                Enums.named(SamplingProtocol.SamplingTool.class, samplingTool),
                Enums.named(SamplingProtocol.CompositingMethod.class, samplingCompositingMethod));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .kebabFormat(soilProfileName, "soilProfileName")
                .maxLength(soilProfileName, 64, "soilProfileName")
                .kebabFormat(cropType, "cropType")
                .maxLength(cropType, 48, "cropType")
                .notNull(sampleDate, "sampleDate")
                .notBlank(labId, "labId")
                .notBlank(labSampleId, "labSampleId")
                .maxLength(samplingTool, 16, "samplingTool")
                .maxLength(samplingCompositingMethod, 16, "samplingCompositingMethod")
                .isTrue(NamedValues.read(LabAnalysisId.class, id) != null, "idIsUuid")
                .whenNotNull(samplingTool, s -> s
                        .notNull(samplingSubsampleCount, "samplingSubsampleCount")
                        .notBlank(samplingTool, "samplingTool")
                        .notBlank(samplingCompositingMethod, "samplingCompositingMethod")
                        .enumValue(samplingTool, SamplingProtocol.SamplingTool.class, "samplingTool")
                        .enumValue(samplingCompositingMethod, SamplingProtocol.CompositingMethod.class, "samplingCompositingMethod"));
    }
}
