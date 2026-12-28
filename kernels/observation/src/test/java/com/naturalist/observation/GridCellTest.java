package com.naturalist.observation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class GridCellTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final Observer observer = Observer.forClass(GridCellTest.class);

    @Test
    void portland_snapsToCell1092_minus2945() {
        GridCell cell = GridCell.of(new Coordinates(45.52, -122.68));
        assertThat(cell).isEqualTo(GridCell.of(1092, -2945));
        assertThat(cell.bounds().south()).isCloseTo(45.5, within(1e-9));
        assertThat(cell.bounds().north()).isCloseTo(45.5 + 1.0 / 24, within(1e-9));
        assertThat(cell.bounds().west()).isCloseTo(-2945.0 / 24, within(1e-9));
        assertThat(cell.bounds().east()).isCloseTo(-2944.0 / 24, within(1e-9));
        assertThat(cell.describe()).isEqualTo("45.50–45.54°N, 122.71–122.67°W");
    }

    @Test
    void southernWestern_pointHasNegativeIndices_andSWLetters() {
        GridCell sydney = GridCell.of(new Coordinates(-33.87, 151.21));
        assertThat(sydney).isEqualTo(GridCell.of(-813, 3629));
        assertThat(sydney.describe()).isEqualTo("33.88–33.83°S, 151.21–151.25°E");

        GridCell rio = GridCell.of(new Coordinates(-22.9, -43.2));
        assertThat(rio).isEqualTo(GridCell.of(-550, -1037));
        assertThat(rio.describe()).isEqualTo("22.92–22.88°S, 43.21–43.17°W");
    }

    @Test
    void exactBoundary_belongsToTheCellItOpens() {
        assertThat(GridCell.of(new Coordinates(45.5, -122.75))).isEqualTo(GridCell.of(1092, -2946));
    }

    @Test
    void exactBoundaries_atSouthernLatitudeAndEasternLongitude_belongToTheCellTheyOpen() {
        assertThat(GridCell.of(new Coordinates(-45.5, 0))).isEqualTo(GridCell.of(-1092, 0));
        assertThat(GridCell.of(new Coordinates(0, 151.25))).isEqualTo(GridCell.of(0, 3630));
    }

    @Test
    void pointsBeyondTheGlobe_andNonFiniteValues_snapToInvalidCells() {
        assertThat(GridCell.of(new Coordinates(91, 0)).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(-91, 0)).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(0, 181)).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(0, -181)).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(Double.NaN, Double.NaN)).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(Double.POSITIVE_INFINITY, 0)).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(0, Double.NEGATIVE_INFINITY)).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(0, Double.NaN)).isValid()).isFalse();
    }

    @Test
    void poles_andAntimeridian_clampToTheLastCell() {
        assertThat(GridCell.of(new Coordinates(90, 180))).isEqualTo(GridCell.of(2159, 4319));
        assertThat(GridCell.of(new Coordinates(-90, -180))).isEqualTo(GridCell.of(-2160, -4320));
    }

    @Test
    void bounds_areValidForEveryCornerOfTheLattice_andNotBeyondIt() {
        MethodObserver methodObserver = observer.forMethod("bounds_areValidForEveryCornerOfTheLattice_andNotBeyondIt");
        assertThat(methodObserver.observable(GridCell.of(2159, 4319).bounds(), "bounds").violations()).isEmpty();
        assertThat(methodObserver.observable(GridCell.of(-2160, -4320).bounds(), "bounds").violations()).isEmpty();
        assertThat(methodObserver.observable(GridCell.of(2160, 0).bounds(), "bounds").violations()).isNotEmpty();
        assertThat(methodObserver.observable(new GridCell.Bounds(1, 1, 0, 1), "bounds").violations()).isNotEmpty();
    }

    @Test
    void equatorStraddle_describesHemisphereBySouthEdge() {
        assertThat(GridCell.of(-1, 0).describe()).startsWith("0.04–0.00°S, 0.00–0.04°E");
    }

    @Test
    void outOfRangeIndices_construct_butAreNotValid() {
        assertThat(GridCell.of(2160, 0).isValid()).isFalse();
        assertThat(GridCell.of(0, -4321).isValid()).isFalse();
        assertThat(GridCell.of(0, 0).isValid()).isTrue();

        MethodObserver methodObserver = observer.forMethod("outOfRangeIndices_construct_butAreNotValid");
        InvariantObservation result = methodObserver.observable(GridCell.of(2160, -4321), "cell");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".cell.latIndex", ".cell.lonIndex");
    }

    @Test
    void postedIndices_parse_blankIsNoClaim_andUnreadableIsNotValid() {
        assertThat(GridCell.of(" 1092 ", "-2945")).isEqualTo(GridCell.of(1092, -2945));
        assertThat(GridCell.of((String) null, null)).isNull();
        assertThat(GridCell.of(" ", "")).isNull();
        assertThat(GridCell.of("1092", null).isValid()).isFalse();
        assertThat(GridCell.of("", "-2945").isValid()).isFalse();
        assertThat(GridCell.of("north", "-2945").isValid()).isFalse();
        assertThat(GridCell.of("1092", "1.5").isValid()).isFalse();
    }

    @Test
    void coordinates_outOfRange_failInvariants() {
        MethodObserver methodObserver = observer.forMethod("coordinates_outOfRange_failInvariants");
        assertThat(methodObserver.observable(new Coordinates(91, 0), "point").violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".point.latitude");
        assertThat(methodObserver.observable(new Coordinates(0, -181), "point").violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".point.longitude");
        assertThat(methodObserver.observable(new Coordinates(45.52, -122.68), "point").violations()).isEmpty();
    }

    @Test
    void gridCell_roundTripsThroughJackson() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        GridCell cell = GridCell.of(1092, -2945);
        String json = mapper.writeValueAsString(cell);
        assertThat(mapper.readValue(json, GridCell.class)).isEqualTo(cell);
    }

    @Test
    void aPointThatIsMissingOrBeyondTheGlobe_isCounted_andAnswersAnInvalidCell() {
        assertThat(GridCell.of((Coordinates) null).isValid()).isFalse();
        assertThat(GridCell.of(new Coordinates(91, 0)).isValid()).isFalse();
        assertThat(counts.violations("GridCell.of.c")).hasSize(1);
        assertThat(counts.violations("GridCell.of.c.latitude")).hasSize(1);
    }

    @Test
    void halfAClaim_isCounted_andNoClaimIsNot() {
        GridCell.of((String) null, null);
        assertThat(counts.violations("GridCell.of.bothIndices")).isEmpty();

        GridCell.of("1092", " ");
        assertThat(counts.violations("GridCell.of.bothIndices")).hasSize(1);
    }

    @Test
    void resolve_withoutAnUpload_orWithACellOffTheLattice_isRefused() {
        assertThatThrownBy(() -> GridCell.resolve(GridCell.of(0, 0), null))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> GridCell.resolve(GridCell.of(2160, 0), null))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("GridCell.resolve.claimed.latIndex")).hasSize(1);
    }
}
