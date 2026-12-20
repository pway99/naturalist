package com.naturalist.chemistry;

import com.naturalist.cache.CacheName;
import com.naturalist.cache.KeyedCache;
import com.naturalist.cache.KeyedCaches;
import com.naturalist.chemistry.compound.CompoundDepiction;
import com.naturalist.chemistry.compound.DepictionId;
import com.naturalist.ddd.Named;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.openscience.cdk.depict.DepictionGenerator;
import org.openscience.cdk.exception.CDKException;
import org.openscience.cdk.graph.ConnectivityChecker;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IAtomContainerSet;
import org.openscience.cdk.io.MDLV2000Writer;
import org.openscience.cdk.modeling.builder3d.ModelBuilder3D;
import org.openscience.cdk.modeling.builder3d.TemplateHandler3D;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smiles.SmilesParser;
import org.openscience.cdk.tools.CDKHydrogenAdder;
import org.openscience.cdk.tools.manipulator.AtomContainerManipulator;
import org.springframework.stereotype.Service;

import javax.vecmath.Point3d;
import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.only;

@Service
class DepictionRenderer {

    private static final Observer observer = Observer.forClass(DepictionRenderer.class);

    /** The gap, in ångströms, left between the fragments of a salt or hydrate laid side by side. */
    private static final double FRAGMENT_GAP = 3.0;

    /** A typical bond length, in ångströms, from a light atom such as O or N to hydrogen. */
    private static final double BOND_TO_HYDROGEN = 0.97;

    /** Unit vectors from a tetrahedron's centre to its four corners. */
    private static final double[][] TETRAHEDRON = {
            {0.577, 0.577, 0.577}, {0.577, -0.577, -0.577}, {-0.577, 0.577, -0.577}, {-0.577, -0.577, 0.577}};

    private final SmilesParser smilesParser = new SmilesParser(SilentChemObjectBuilder.getInstance());
    private final DepictionGenerator depictionGenerator = new DepictionGenerator()
            .withSize(900, 700)
            .withAtomColors()
            .withZoom(2.5)
            .withFillToFit();
    private final KeyedCache<DepictionId, DepictionSvg> svgs;
    private final KeyedCache<DepictionId, DepictionStructure> structures;
    private final Object modelBuilderLock = new Object();
    private final Map<String, ModelBuilder3D> modelBuilders = new ConcurrentHashMap<>();

    DepictionRenderer(KeyedCaches caches) {
        Objects.requireNonNull(caches, "caches");
        this.svgs = caches.create(CacheName.of("compound-depiction-svg"), DepictionRenderer.class,
                DepictionId::toString, DepictionSvg.class);
        this.structures = caches.create(CacheName.of("compound-structure-molfile"), DepictionRenderer.class,
                DepictionId::toString, DepictionStructure.class);
    }

    /**
     * A depiction drawn as SVG, identified by the depiction it was drawn from. A read model, projected from a stored
     * {@link CompoundDepiction} and cached under its key. Only a drawing that rendered is cached.
     */
    record DepictionSvg(DepictionId depictionId, String svg) implements ReadModel, Named<DepictionId> {

        @Override
        public DepictionId key() {
            return depictionId;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityId(depictionId, "depictionId")
                    .notBlank(svg, "svg");
        }
    }

    /**
     * The outcome of building a depiction's 3D model, identified by the depiction it was built from: its molfile,
     * or null when CDK could not build one. A read model, projected from a stored {@link CompoundDepiction} and
     * cached under its key. A failed build is cached as well, because it is deterministic: the same SMILES fails
     * the same way on every retry, so it is noticed once rather than on every page view.
     */
    record DepictionStructure(DepictionId depictionId, @Nullable String molfile)
            implements ReadModel, Named<DepictionId> {

        @Override
        public DepictionId key() {
            return depictionId;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityId(depictionId, "depictionId")
                    .whenNotNull(molfile, c -> c.notBlank(molfile, "molfile"));
        }
    }

    /**
     * The depiction's SVG, or null when its SMILES cannot be rendered. A failure is noticed here and
     * not cached, so the caller answers "no depiction" and a later request tries again.
     */
    @Nullable
    String renderSvg(CompoundDepiction depiction) {
        MethodObserver methodObserver = observer.forMethod("renderSvg");
        methodObserver.arguments(i -> i
                .namedEntity(depiction, "depiction", only(CompoundDepiction::id, CompoundDepiction::smiles)))
                .throwWhenInvalid();
        Optional<DepictionSvg> drawn = svgs.get(depiction.id(), key -> {
            try {
                IAtomContainer molecule = smilesParser.parseSmiles(depiction.smiles());
                return Optional.of(new DepictionSvg(key, depictionGenerator.depict(molecule).toSvgStr()));
            } catch (CDKException | RuntimeException e) {
                methodObserver.noticeError("smilesRender", e, Handling.SWALLOWED);
                return Optional.empty();
            }
        });
        if (drawn.isEmpty()) {
            // the failed render was noticed in the loader and is not cached, so a later request tries again
            return null;
        }
        DepictionSvg svg = drawn.get();
        if (methodObserver.state(s -> s
                .readModel(svg, "svg")
                .isTrue(depiction.id().equals(svg.key()), "svgForDepiction"))
                .observe(Level.WARN)
                .isNotValid()) {
            // a rule-breaking or mismatched cached entry is dropped, so the next request draws it again
            svgs.remove(depiction.id());
            return null;
        }
        return svg.svg();
    }

    /**
     * The depiction as an MDL molfile with 3D coordinates and explicit hydrogens, for the page's 3D
     * viewer, or null when CDK cannot build a 3D model from its SMILES. The fragments of a salt or
     * hydrate are laid side by side rather than on top of one another. Unlike the SVG, a failure is
     * cached: building the model is deterministic, so it is noticed once and the page shows the 2D
     * depiction alone from then on.
     */
    @Nullable
    String renderMolfile(CompoundDepiction depiction) {
        MethodObserver methodObserver = observer.forMethod("renderMolfile");
        methodObserver.arguments(i -> i
                .namedEntity(depiction, "depiction", only(CompoundDepiction::id, CompoundDepiction::smiles)))
                .throwWhenInvalid();
        @Nullable DepictionStructure structure = structures.get(depiction.id(), key -> {
            try {
                return Optional.of(new DepictionStructure(key, molfile(depiction.smiles())));
            } catch (CDKException | CloneNotSupportedException | IOException | RuntimeException e) {
                methodObserver.noticeError("molfileBuild3d", e, Handling.SWALLOWED);
                return Optional.of(new DepictionStructure(key, null));
            }
        }).orElse(null);
        if (methodObserver.state(s -> s
                .readModel(structure, "structure")
                .isTrue(structure != null && depiction.id().equals(structure.key()), "structureForDepiction"))
                .observe(Level.WARN)
                .isNotValid()) {
            // an absent, rule-breaking or mismatched cached entry is dropped, so the next request builds it again
            structures.remove(depiction.id());
            return null;
        }
        return structure.molfile();
    }

    private String molfile(String smiles) throws CDKException, CloneNotSupportedException, IOException {
        IAtomContainer molecule = smilesParser.parseSmiles(smiles);
        AtomContainerManipulator.percieveAtomTypesAndConfigureAtoms(molecule);
        CDKHydrogenAdder.getInstance(molecule.getBuilder()).addImplicitHydrogens(molecule);
        AtomContainerManipulator.convertImplicitToExplicitHydrogens(molecule);
        IAtomContainerSet fragments = ConnectivityChecker.partitionIntoMolecules(molecule);
        IAtomContainer model = molecule.getBuilder().newAtomContainer();
        double nextMinX = 0.0;
        for (IAtomContainer fragment : fragments.atomContainers()) {
            IAtomContainer placed;
            if (heavyAtomCount(fragment) <= 1) {
                // a lone ion, water or ammonium: CDK's builder cannot place it, and its shape is fixed
                placeAroundCentre(fragment);
                placed = fragment;
            } else {
                placed = withCoordinates(fragment);
            }
            nextMinX = placeFrom(placed, nextMinX) + FRAGMENT_GAP;
            model.add(placed);
        }
        StringWriter out = new StringWriter();
        try (MDLV2000Writer writer = new MDLV2000Writer(out)) {
            writer.write(model);
        }
        return out.toString();
    }

    private static int heavyAtomCount(IAtomContainer fragment) {
        int count = 0;
        for (IAtom atom : fragment.atoms()) {
            if (!isHydrogen(atom)) {
                count++;
            }
        }
        return count;
    }

    private static boolean isHydrogen(IAtom atom) {
        return Integer.valueOf(1).equals(atom.getAtomicNumber());
    }

    /**
     * Places a fragment of at most one heavy atom: the heavy atom at the origin and each hydrogen at
     * a corner of a tetrahedron around it, BOND_TO_HYDROGEN away. Water comes out at 109.5° rather than
     * 104.5°, close enough for a model to look at.
     */
    private static void placeAroundCentre(IAtomContainer fragment) {
        int corner = 0;
        for (IAtom atom : fragment.atoms()) {
            if (isHydrogen(atom) && corner < TETRAHEDRON.length) {
                double[] direction = TETRAHEDRON[corner++];
                atom.setPoint3d(new Point3d(direction[0] * BOND_TO_HYDROGEN, direction[1] * BOND_TO_HYDROGEN,
                        direction[2] * BOND_TO_HYDROGEN));
            } else {
                atom.setPoint3d(new Point3d(0.0, 0.0, 0.0));
            }
        }
    }

    /** Moves the fragment along x so its leftmost atom sits at minX; answers its rightmost x after the move. */
    private static double placeFrom(IAtomContainer fragment, double minX) {
        double lowest = Double.POSITIVE_INFINITY;
        double highest = Double.NEGATIVE_INFINITY;
        for (IAtom atom : fragment.atoms()) {
            lowest = Math.min(lowest, atom.getPoint3d().x);
            highest = Math.max(highest, atom.getPoint3d().x);
        }
        double shift = minX - lowest;
        for (IAtom atom : fragment.atoms()) {
            atom.getPoint3d().x += shift;
        }
        return highest + shift;
    }

    /**
     * Builds the fragment's 3D coordinates with the MM2 force field, or with MMFF94 when MM2 has no
     * atom type for one of its atoms. Each covers ions the other lacks: MM2 has no carbonate oxygen,
     * MMFF94 no nitrate or sulfate oxygen. MM2 builds a copy, so a failed attempt leaves nothing
     * behind for MMFF94; answers the fragment that carries the coordinates.
     */
    private IAtomContainer withCoordinates(IAtomContainer fragment)
            throws CDKException, CloneNotSupportedException, IOException {
        IAtomContainer copy = fragment.clone();
        // ModelBuilder3D keeps state between calls; one model is built at a time
        synchronized (modelBuilderLock) {
            try {
                modelBuilder("mm2").generate3DCoordinates(copy, false);
                return copy;
            } catch (CDKException e) {
                observer.noticeError("withCoordinates", "mm2Build3d", e, Handling.SWALLOWED);
            }
            modelBuilder("mmff94").generate3DCoordinates(fragment, false);
            return fragment;
        }
    }

    /** Loads the ring templates and the force field on first use; the caller holds modelBuilderLock. */
    private ModelBuilder3D modelBuilder(String forceField) throws CDKException {
        ModelBuilder3D builder = modelBuilders.get(forceField);
        if (builder == null) {
            builder = ModelBuilder3D.getInstance(TemplateHandler3D.getInstance(), forceField,
                    SilentChemObjectBuilder.getInstance());
            modelBuilders.put(forceField, builder);
        }
        return builder;
    }
}
