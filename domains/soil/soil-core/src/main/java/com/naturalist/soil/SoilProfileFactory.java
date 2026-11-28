package com.naturalist.soil;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.soil.observation.LabAnalysis;
import com.naturalist.soil.observation.LabAnalysisId;
import com.naturalist.soil.observation.LabAnalysisInfo;
import com.naturalist.soil.observation.LabAnalysisInfoQuery;
import com.naturalist.soil.observation.MicroNutrients;
import com.naturalist.soil.observation.NutrientName;
import com.naturalist.soil.observation.NutrientPanel;
import com.naturalist.soil.observation.NutrientReading;
import com.naturalist.soil.observation.NutrientReadingQuery;
import com.naturalist.soil.observation.Nutrients;
import com.naturalist.soil.observation.PrimaryNutrients;
import com.naturalist.soil.observation.ReportedOptimum;
import com.naturalist.soil.observation.ReportedOptimumCollection;
import com.naturalist.soil.observation.ReportedOptimumQuery;
import com.naturalist.soil.observation.ReportedRecommendation;
import com.naturalist.soil.observation.ReportedRecommendationCollection;
import com.naturalist.soil.observation.ReportedRecommendationQuery;
import com.naturalist.soil.observation.SecondaryNutrients;
import com.naturalist.soil.observation.SoilPhysicalCharacteristics;
import com.naturalist.soil.observation.SoilPhysicalCharacteristicsQuery;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Name-keyed assembly of the {@link SoilProfile} read model from its persisted parts: the
 * {@link SoilProfileInfo} root, its {@link LabAnalysisInfo} headers, and — per analysis — the
 * {@link NutrientReading}s (bucketed into a {@link NutrientPanel} by {@link NutrientName} via the
 * {@link Nutrients} catalog) and the {@link SoilPhysicalCharacteristics} row.
 * <p>
 * Package-private concrete factory (no interface, no {@code Impl} suffix) per ADR-020, mirroring
 * {@code InsectFactory}. Per the producer/consumer rule (ADR-017) it validates its own
 * arguments with {@code throwWhenInvalid()} but only observes the assembled profile (metrics).
 */
@DomainService
class SoilProfileFactory {

    private static final Observer observer = Observer.forClass(SoilProfileFactory.class);

    private final SoilProfileInfoQuery soilProfileInfoQuery;
    private final LabAnalysisInfoQuery labAnalysisInfoQuery;
    private final NutrientReadingQuery nutrientReadingQuery;
    private final SoilPhysicalCharacteristicsQuery physicalCharacteristicsQuery;
    private final ReportedOptimumQuery reportedOptimumQuery;
    private final ReportedRecommendationQuery reportedRecommendationQuery;

    SoilProfileFactory(SoilProfileInfoQuery soilProfileInfoQuery,
                       LabAnalysisInfoQuery labAnalysisInfoQuery,
                       NutrientReadingQuery nutrientReadingQuery,
                       SoilPhysicalCharacteristicsQuery physicalCharacteristicsQuery,
                       ReportedOptimumQuery reportedOptimumQuery,
                       ReportedRecommendationQuery reportedRecommendationQuery) {
        Objects.requireNonNull(soilProfileInfoQuery, "soilProfileInfoQuery");
        Objects.requireNonNull(labAnalysisInfoQuery, "labAnalysisInfoQuery");
        Objects.requireNonNull(nutrientReadingQuery, "nutrientReadingQuery");
        Objects.requireNonNull(physicalCharacteristicsQuery, "physicalCharacteristicsQuery");
        Objects.requireNonNull(reportedOptimumQuery, "reportedOptimumQuery");
        Objects.requireNonNull(reportedRecommendationQuery, "reportedRecommendationQuery");
        this.soilProfileInfoQuery = soilProfileInfoQuery;
        this.labAnalysisInfoQuery = labAnalysisInfoQuery;
        this.nutrientReadingQuery = nutrientReadingQuery;
        this.physicalCharacteristicsQuery = physicalCharacteristicsQuery;
        this.reportedOptimumQuery = reportedOptimumQuery;
        this.reportedRecommendationQuery = reportedRecommendationQuery;
    }

    Optional<SoilProfile> buildByName(SoilProfileName name) {
        MethodObserver methodObserver = observer.forMethod("buildByName");
        methodObserver.arguments(i -> i
                .entityName(name, "name"))
                .throwWhenInvalid();
        return soilProfileInfoQuery.getByName(name)
                .map(info -> new SoilProfile(info, assembleAnalyses(name, methodObserver)))
                .map(soilProfile -> {
                    methodObserver.state(s -> s
                            .readModel(soilProfile, "soilProfile"))
                            .observe(Level.WARN);
                    return soilProfile;
                });
    }

    /**
     * Assembles every analysis of a profile with a fixed number of queries rather than four per
     * analysis: collect the profile's lab-analysis ids, batch-fetch each observation type across
     * that id set in one call, group the results by analysis, and compose each analysis from its
     * bucket. The per-analysis {@code forLabAnalysisId} loop this replaces was the N+1 the runtime
     * select gate flags on {@code SoilProfileQueryImpl.getBySoilProfileName}.
     * <p>
     * A stored part whose analysis id did not read cannot be attributed to an analysis: it is counted and left
     * out, and the rest of the profile assembles. A second physical row for one analysis, or a second reading of
     * one nutrient, breaks the 1:1 grain the DDL enforces: it is counted and the first is kept.
     */
    private List<LabAnalysis> assembleAnalyses(SoilProfileName name, MethodObserver buildByNameObserver) {
        List<LabAnalysisInfo> infos = attributable(labAnalysisInfoQuery.forSoilProfileName(name).stream().toList(),
                LabAnalysisInfo::id, "analysisIdRead", buildByNameObserver);
        if (infos.isEmpty()) {
            return List.of();
        }
        Set<LabAnalysisId> ids = infos.stream().map(LabAnalysisInfo::id).collect(Collectors.toSet());

        Map<LabAnalysisId, List<NutrientReading>> readingsByAnalysis =
                attributable(nutrientReadingQuery.forLabAnalysisIds(ids).stream().toList(),
                        NutrientReading::labAnalysisId, "readingAnalysisIdRead", buildByNameObserver).stream()
                        .collect(Collectors.groupingBy(NutrientReading::labAnalysisId));
        Map<LabAnalysisId, SoilPhysicalCharacteristics> physicalByAnalysis =
                attributable(physicalCharacteristicsQuery.forLabAnalysisIds(ids).stream().toList(),
                        SoilPhysicalCharacteristics::labAnalysisId, "physicalAnalysisIdRead", buildByNameObserver)
                        .stream()
                        .collect(Collectors.toMap(SoilPhysicalCharacteristics::labAnalysisId,
                                Function.identity(),
                                (first, second) -> keepFirst(first, "onePhysicalRowPerAnalysis", buildByNameObserver)));
        Map<LabAnalysisId, List<ReportedOptimum>> optimaByAnalysis =
                attributable(reportedOptimumQuery.forLabAnalysisIds(ids).stream().toList(),
                        ReportedOptimum::labAnalysisId, "optimumAnalysisIdRead", buildByNameObserver).stream()
                        .collect(Collectors.groupingBy(ReportedOptimum::labAnalysisId));
        Map<LabAnalysisId, List<ReportedRecommendation>> recommendationsByAnalysis =
                attributable(reportedRecommendationQuery.forLabAnalysisIds(ids).stream().toList(),
                        ReportedRecommendation::labAnalysisId, "recommendationAnalysisIdRead", buildByNameObserver)
                        .stream()
                        .collect(Collectors.groupingBy(ReportedRecommendation::labAnalysisId));

        return infos.stream()
                .map(info -> new LabAnalysis(
                        info,
                        assemblePanel(readingsByAnalysis.getOrDefault(info.id(), List.of()), buildByNameObserver),
                        Optional.ofNullable(physicalByAnalysis.get(info.id())),
                        // Beside the panel, never inside it — the readings are measurement, these are
                        // the lab's targets for the submitted crop and the advice it gave about them.
                        ReportedOptimumCollection.of(optimaByAnalysis.getOrDefault(info.id(), List.of())),
                        ReportedRecommendationCollection.of(
                                recommendationsByAnalysis.getOrDefault(info.id(), List.of()))))
                .toList();
    }

    /**
     * Buckets an analysis's readings into the panel's named slots. A slot with no matching reading
     * stays empty — the lab did not report that nutrient. This is the intended path, not a
     * degraded one: the slots name the FGL tomato panel, and another crop's panel legitimately
     * omits rows.
     */
    private NutrientPanel assemblePanel(List<NutrientReading> readings, MethodObserver buildByNameObserver) {
        Map<NutrientName, NutrientReading> byName = readings.stream()
                .collect(Collectors.toMap(NutrientReading::nutrientName, Function.identity(),
                        (first, second) -> keepFirst(first, "oneReadingPerNutrient", buildByNameObserver)));
        return new NutrientPanel(
                new PrimaryNutrients(
                        slot(byName, Nutrients.NITRATE_N),
                        slot(byName, Nutrients.PHOSPHORUS_P2O5),
                        slot(byName, Nutrients.POTASSIUM_EXCHANGEABLE),
                        slot(byName, Nutrients.POTASSIUM_SOLUBLE)),
                new SecondaryNutrients(
                        slot(byName, Nutrients.CALCIUM_EXCHANGEABLE),
                        slot(byName, Nutrients.CALCIUM_SOLUBLE),
                        slot(byName, Nutrients.MAGNESIUM_EXCHANGEABLE),
                        slot(byName, Nutrients.MAGNESIUM_SOLUBLE),
                        slot(byName, Nutrients.SODIUM_EXCHANGEABLE),
                        slot(byName, Nutrients.SODIUM_SOLUBLE),
                        slot(byName, Nutrients.SULFATE)),
                new MicroNutrients(
                        slot(byName, Nutrients.ZINC),
                        slot(byName, Nutrients.MANGANESE),
                        slot(byName, Nutrients.IRON),
                        slot(byName, Nutrients.COPPER),
                        slot(byName, Nutrients.BORON),
                        slot(byName, Nutrients.CHLORIDE)));
    }

    private static Optional<NutrientReading> slot(Map<NutrientName, NutrientReading> byName,
                                                  NutrientName nutrientName) {
        return Optional.ofNullable(byName.get(nutrientName));
    }

    /** The rows whose analysis id read, each one that did not counted under {@code constraint} at WARN. */
    private static <T> List<T> attributable(List<T> rows, Function<T, LabAnalysisId> analysisIdOf, String constraint,
                                            MethodObserver buildByNameObserver) {
        return rows.stream()
                .filter(row -> !buildByNameObserver.state(s -> s
                        .notNull(analysisIdOf.apply(row), constraint))
                        .observe(Level.WARN)
                        .isNotValid())
                .toList();
    }

    /** The first of two rows that share a key the grain makes unique, the second counted under {@code constraint}. */
    private static <T> T keepFirst(T first, String constraint, MethodObserver buildByNameObserver) {
        buildByNameObserver.state(s -> s
                .isTrue(false, constraint))
                .observe(Level.WARN);
        return first;
    }
}
