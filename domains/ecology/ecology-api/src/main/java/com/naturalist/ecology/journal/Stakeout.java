package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Aggregate;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.GridCell;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A stakeout: a naturalist settled in to see what comes to one target. The aggregate of its {@link StakeoutInfo}
 * root, what the stakeout itself is, and the {@link StakeoutFind}s, what came to the target. An empty list of finds
 * means "watched, saw nothing", and that is data. Written, revised, deleted and read as a unit.
 *
 * <p>The rules that span the root and its finds live here: every find carries the info's id
 * ({@code findsBelongToStakeout}), the target is not among the finds ({@code targetNotFound}), and no two finds share
 * a subject and kind ({@code findsDistinct}).
 */
public record Stakeout(StakeoutInfo info, List<StakeoutFind> finds) implements Aggregate {

    /** The stakeout of the root and its finds. */
    public static Stakeout of(StakeoutInfo info, List<StakeoutFind> finds) {
        return new Stakeout(info, finds);
    }

    public Stakeout withInfo(StakeoutInfo info) {
        return new Stakeout(info, finds);
    }

    public Stakeout withFinds(List<StakeoutFind> finds) {
        return new Stakeout(info, finds);
    }

    // ── Root delegates ───────────────────────────────────────────────────────

    public StakeoutId id() {
        return info.id();
    }

    public NaturalistName observedBy() {
        return info.observedBy();
    }

    public Participant target() {
        return info.target();
    }

    public Instant startedOn() {
        return info.startedOn();
    }

    public Duration duration() {
        return info.duration();
    }

    public @Nullable ZoneName zone() {
        return info.zone();
    }

    public @Nullable SubZoneName subZone() {
        return info.subZone();
    }

    public @Nullable GridCell area() {
        return info.area();
    }

    public @Nullable String notes() {
        return info.notes();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(info, "info")
                .observableCollection(finds, "finds")
                .isTrue(findsBelongToStakeout(), "findsBelongToStakeout")
                .isTrue(targetNotFound(), "targetNotFound")
                .isTrue(findsDistinct(), "findsDistinct");
    }

    private boolean findsBelongToStakeout() {
        if (info == null || finds == null) {
            return true;
        }
        return finds.stream().allMatch(find -> find == null || Objects.equals(info.id(), find.stakeoutId()));
    }

    private boolean targetNotFound() {
        if (info == null || info.target() == null || finds == null) {
            return true;
        }
        EntityRef target = info.target().subject();
        return finds.stream().noneMatch(find -> find != null && find.subject() != null && find.subject().equals(target));
    }

    private boolean findsDistinct() {
        if (finds == null) {
            return true;
        }
        Set<List<Object>> seen = new HashSet<>();
        for (StakeoutFind find : finds) {
            if (find != null && !seen.add(Arrays.asList(find.subject(), find.kind()))) {
                return false;
            }
        }
        return true;
    }
}
