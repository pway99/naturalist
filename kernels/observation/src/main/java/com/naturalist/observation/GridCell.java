package com.naturalist.observation;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * A cell of a fixed lattice over the earth, 2.5 arc-minutes (1/24 degree) on a side, and the only
 * form of location the app keeps for an observation. A point is snapped to the cell that contains
 * it; the point itself is then forgotten, so a stored area says roughly where an observation was
 * made without saying exactly.
 *
 * <p>Cell {@code (latIndex, lonIndex)} spans latitudes {@code latIndex/24} to
 * {@code (latIndex+1)/24} and longitudes {@code lonIndex/24} to {@code (lonIndex+1)/24}. A cell
 * owns its south and west edges, so an exact boundary belongs to the cell it opens. Latitude 90
 * and longitude 180 have no cell to open and clamp to the last one.
 *
 * <p>The lattice nests inside the USGS 7.5-minute quadrangle grid: each quadrangle is exactly three
 * cells wide and three cells tall. That is a property of the lattice and nothing more; the app does
 * not name or look up quadrangles.
 *
 * <p>Like the other value objects here, the factories always construct and validity is a
 * property: an out-of-range pair is a cell whose {@link #isValid()} is false.
 */
public record GridCell(int latIndex, int lonIndex) implements ValueObject {

    /** Cells per degree: the lattice is 2.5 arc-minutes, so 60 / 2.5. */
    private static final int CELLS_PER_DEGREE = 24;

    private static final int MIN_LAT_INDEX = -90 * CELLS_PER_DEGREE;

    private static final int MAX_LAT_INDEX = 90 * CELLS_PER_DEGREE - 1;

    private static final int MIN_LON_INDEX = -180 * CELLS_PER_DEGREE;

    private static final int MAX_LON_INDEX = 180 * CELLS_PER_DEGREE - 1;

    /** The invalid cell a factory answers for what names no place: beyond the last cell both ways. */
    private static final GridCell OFF_THE_LATTICE = new GridCell(MAX_LAT_INDEX + 1, MAX_LON_INDEX + 1);

    private static final Observer observer = Observer.forClass(GridCell.class);

    /** The edges of a cell in decimal degrees. */
    public record Bounds(double south, double north, double west, double east) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .inRange(south, -90.0, 90.0, "south")
                    .inRange(north, -90.0, 90.0, "north")
                    .greaterThan(north, south, "north")
                    .inRange(west, -180.0, 180.0, "west")
                    .inRange(east, -180.0, 180.0, "east")
                    .greaterThan(east, west, "east");
        }
    }

    /**
     * The cell that contains {@code c}. Latitude exactly 90 and longitude exactly 180 have no cell
     * to open and clamp to the last one. No point, a point beyond the globe, and a point whose
     * latitude or longitude is not a finite number are counted at {@code WARN}, and answered with a
     * cell whose {@link #isValid()} is false rather than with a plausible place.
     */
    public static GridCell of(Coordinates c) {
        return observer.arguments("of", i -> i
                .valueObject(c, "c"))
                .observe(Level.WARN)
                .whenValid(() -> new GridCell(
                        indexOf(c.latitude(), 90.0, MAX_LAT_INDEX),
                        indexOf(c.longitude(), 180.0, MAX_LON_INDEX)))
                .otherwise(() -> OFF_THE_LATTICE);
    }

    private static int indexOf(double degrees, double edge, int lastIndex) {
        if (degrees == edge) return lastIndex;
        return (int) Math.floor(degrees * CELLS_PER_DEGREE);
    }

    private static boolean latInRange(int index) {
        return index >= MIN_LAT_INDEX && index <= MAX_LAT_INDEX;
    }

    private static boolean lonInRange(int index) {
        return index >= MIN_LON_INDEX && index <= MAX_LON_INDEX;
    }

    /** The cell with these indices, exactly as given. */
    public static GridCell of(int latIndex, int lonIndex) {
        return new GridCell(latIndex, lonIndex);
    }

    /**
     * The cell named by two index strings, as a form posts them. Null when neither is given (both
     * null or blank): no cell was claimed. Only one given, which is counted at {@code INFO}, or either
     * not an integer, is a cell whose {@link #isValid()} is false, like any other cell off the lattice.
     */
    public static @Nullable GridCell of(@Nullable String latIndex, @Nullable String lonIndex) {
        if (observer.arguments("of", i -> i
                .isTrue(StringUtils.isBlank(latIndex) == StringUtils.isBlank(lonIndex), "bothIndices"))
                .observe(Level.INFO)
                .isNotValid()) {
            return OFF_THE_LATTICE;
        }
        if (StringUtils.isBlank(latIndex)) return null;
        return new GridCell(parseIndex(latIndex, MAX_LAT_INDEX), parseIndex(lonIndex, MAX_LON_INDEX));
    }

    private static int parseIndex(@Nullable String index, int lastIndex) {
        return NumberUtils.toInt(StringUtils.trim(index), lastIndex + 1);
    }

    /**
     * The area an observation made from {@code upload} records. The cell the client already
     * derived on the device wins; a photo uploaded without one is read for its EXIF fix; neither
     * leaves the area null. This is the one place the rule lives: commands call it, adapters
     * never do.
     */
    public static @Nullable GridCell resolve(@Nullable GridCell claimed, ImageUpload upload) {
        observer.arguments("resolve", i -> i
                .valueObjectOrNull(claimed, "claimed")
                .valueObject(upload, "upload"))
                .throwWhenInvalid();
        return claimed != null ? claimed : upload.gps().map(GridCell::of).orElse(null);
    }

    public Bounds bounds() {
        return new Bounds(
                (double) latIndex / CELLS_PER_DEGREE,
                (double) (latIndex + 1) / CELLS_PER_DEGREE,
                (double) lonIndex / CELLS_PER_DEGREE,
                (double) (lonIndex + 1) / CELLS_PER_DEGREE);
    }

    /**
     * The cell's extent in plain words, such as {@code 45.50–45.54°N, 122.71–122.67°W}: latitude
     * then longitude, each from its south or west edge to its north or east edge as absolute
     * values. The hemisphere letter follows the south or west edge, so a cell straddling the
     * equator reads {@code 0.04–0.00°S}.
     */
    public String describe() {
        Bounds b = bounds();
        return String.format(Locale.ROOT, "%.2f–%.2f°%s, %.2f–%.2f°%s",
                Math.abs(b.south()), Math.abs(b.north()), b.south() >= 0 ? "N" : "S",
                Math.abs(b.west()), Math.abs(b.east()), b.west() >= 0 ? "E" : "W");
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(latInRange(latIndex), "latIndex")
                .isTrue(lonInRange(lonIndex), "lonIndex");
    }

    /**
     * True when this cell satisfies its own {@link #invariants()}: both indices lie on the
     * lattice. The same conditions, as a plain predicate for callers that only need the verdict.
     * Not part of the JSON form: the two indices say it all.
     */
    @JsonIgnore
    public boolean isValid() {
        return latInRange(latIndex) && lonInRange(lonIndex);
    }
}
