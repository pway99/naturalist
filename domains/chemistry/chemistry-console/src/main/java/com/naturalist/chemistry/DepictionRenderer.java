package com.naturalist.chemistry;

import com.naturalist.cache.CacheName;
import com.naturalist.cache.KeyedCache;
import com.naturalist.cache.KeyedCaches;
import com.naturalist.chemistry.compound.CompoundDepiction;
import com.naturalist.chemistry.compound.DepictionId;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.openscience.cdk.depict.DepictionGenerator;
import org.openscience.cdk.exception.CDKException;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smiles.SmilesParser;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Optional;

@Service
class DepictionRenderer {

    private static final Observer observer = Observer.forClass(DepictionRenderer.class);

    private final SmilesParser smilesParser = new SmilesParser(SilentChemObjectBuilder.getInstance());
    private final DepictionGenerator depictionGenerator = new DepictionGenerator()
            .withSize(900, 700)
            .withAtomColors()
            .withZoom(2.5)
            .withFillToFit();
    private final KeyedCache<DepictionId, String> svgs;

    DepictionRenderer(KeyedCaches caches) {
        Objects.requireNonNull(caches, "caches");
        this.svgs = caches.create(CacheName.of("compound-depiction-svg"), DepictionRenderer.class,
                DepictionId::toString, String.class);
    }

    /**
     * The depiction's SVG, or null when its SMILES cannot be rendered. A failure is noticed here and
     * not cached, so the caller answers "no depiction" and a later request tries again.
     */
    @Nullable
    String renderSvg(CompoundDepiction depiction) {
        MethodObserver methodObserver = observer.forMethod("renderSvg");
        methodObserver.arguments(i -> i
                .observable(depiction, "depiction"))
                .throwWhenInvalid();
        return svgs.get(depiction.id(), key -> {
            try {
                IAtomContainer molecule = smilesParser.parseSmiles(depiction.smiles());
                return Optional.of(depictionGenerator.depict(molecule).toSvgStr());
            } catch (CDKException | RuntimeException e) {
                methodObserver.noticeError("smilesRender", e, Handling.SWALLOWED);
                return Optional.empty();
            }
        }).orElse(null);
    }
}
