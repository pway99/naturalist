package com.naturalist.chemistry;

import com.naturalist.cache.InMemoryKeyedCaches;
import com.naturalist.chemistry.compound.CompoundDepiction;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.compound.DepictionId;
import com.naturalist.observability.MeterNames;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DepictionRendererTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private DepictionRenderer renderer;

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
        renderer = new DepictionRenderer(new InMemoryKeyedCaches());
    }

    @AfterEach
    void unbindMeters() {
        // The global registry outlives the test; leave no cache meter behind for other tests' registries to replay.
        Metrics.globalRegistry.getMeters().stream()
                .filter(m -> m.getId().getName().startsWith("naturalist.cache."))
                .forEach(Metrics.globalRegistry::remove);
        Metrics.removeRegistry(meters);
    }

    private static CompoundDepiction depiction(String smiles) {
        return new CompoundDepiction(DepictionId.create(), CompoundName.of("urea"), smiles, "a note");
    }

    private double cachedSvgs() {
        return meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "compound-depiction-svg")
                .tag(MeterNames.CACHE_TYPE, MeterNames.KEYED).gauge().value();
    }

    private double smilesRenderFailures() {
        return meters.find(MeterNames.CHECK).tag(MeterNames.KIND, "caught").tag(MeterNames.METHOD, "renderSvg").counters().stream()
                .filter(c -> c.getId().getTag(MeterNames.NAME).endsWith(".smilesRender"))
                .mapToDouble(Counter::count)
                .sum();
    }

    private double cachedStructures() {
        return meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "compound-structure-molfile")
                .tag(MeterNames.CACHE_TYPE, MeterNames.KEYED).gauge().value();
    }

    private double structureBuildFailures() {
        return meters.find(MeterNames.CHECK).tag(MeterNames.KIND, "caught").tag(MeterNames.METHOD, "renderMolfile").counters().stream()
                .filter(c -> c.getId().getTag(MeterNames.NAME).endsWith(".molfileBuild3d"))
                .mapToDouble(Counter::count)
                .sum();
    }

    @Test
    void renderSvg_validSmiles_isCached() {
        CompoundDepiction urea = depiction("NC(N)=O");

        String first = renderer.renderSvg(urea);
        String second = renderer.renderSvg(urea);

        assertThat(first).startsWith("<?xml").contains("<svg");
        assertThat(second).isEqualTo(first);
        assertThat(cachedSvgs()).isEqualTo(1.0);
    }

    @Test
    void renderSvg_unparseableSmiles_isNoticed_notCached_andRetried() {
        CompoundDepiction broken = depiction("not-a-smiles(((");

        assertThat(renderer.renderSvg(broken)).isNull();
        assertThat(cachedSvgs()).isZero();
        assertThat(smilesRenderFailures()).isEqualTo(1.0);

        assertThat(renderer.renderSvg(broken)).isNull();
        assertThat(cachedSvgs()).isZero();
        assertThat(smilesRenderFailures()).isEqualTo(2.0);
    }

    @Test
    void renderMolfile_validSmiles_isCached() {
        CompoundDepiction urea = depiction("NC(N)=O");

        String first = renderer.renderMolfile(urea);
        String second = renderer.renderMolfile(urea);

        assertThat(first).contains("V2000").contains("M  END");
        assertThat(second).isEqualTo(first);
        assertThat(cachedStructures()).isEqualTo(1.0);
    }

    @Test
    void renderMolfile_failedBuild_isNoticedOnce_andCached() {
        CompoundDepiction broken = depiction("not-a-smiles(((");

        assertThat(renderer.renderMolfile(broken)).isNull();
        assertThat(renderer.renderMolfile(broken)).isNull();

        assertThat(cachedStructures()).isEqualTo(1.0);
        assertThat(structureBuildFailures()).isEqualTo(1.0);
    }
}
