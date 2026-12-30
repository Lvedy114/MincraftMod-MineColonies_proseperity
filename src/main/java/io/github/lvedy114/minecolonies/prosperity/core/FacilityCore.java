package io.github.lvedy114.minecolonies.prosperity.core;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IRSComponent;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeRecipes;
import io.github.lvedy114.minecolonies.prosperity.config.ProsperityConfig;
import io.github.lvedy114.minecolonies.prosperity.housing.HousingRules;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomScanner;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Exact, inclusive 3D bounds. Claims are read from the native index, including unloaded chunks. */
public final class FacilityCore extends AbstractCore {
    FacilityCore(IBuilding building, CoreState state) { super(building, state); }

    private static ManagedArea bounds(BlockPos pos, boolean residence, int level) {
        if (!residence) return UpgradeRecipes.builderArea(pos, level);
        int r = ProsperityConfig.radius(level);
        return ManagedArea.between(pos.offset(-r, -r, -r), pos.offset(r, r, r));
    }

    public ManagedArea maximum() {
        return maximum(colony(), position(), residence(), building.getMaxBuildingLevel());
    }

    public ManagedArea limit() {
        return maximum(colony(), position(), residence(), level());
    }

    public static ManagedArea maximum(IColony colony, BlockPos p, boolean residence, int level) {
        var raw = bounds(p, residence, level);
        var world = colony.getWorld();
        var box = ManagedArea.between(raw.min().atY(Math.max(world.getMinBuildHeight(), raw.min().getY())),
                raw.max().atY(Math.min(world.getMaxBuildHeight() - 1, raw.max().getY())));
        for (int x = box.min().getX() >> 4; x <= box.max().getX() >> 4; x++) {
            for (int z = box.min().getZ() >> 4; z <= box.max().getZ() >> 4; z++) {
                var chunk = new ChunkPos(x, z);
                var claim = IColonyManager.getInstance().getClaimData(world.dimension(), chunk);
                if (claim != null && claim.getOwningColony() == colony.getID()) continue;
                var outside = new ManagedArea(new BlockPos(chunk.getMinBlockX(), box.min().getY(), chunk.getMinBlockZ()),
                        new BlockPos(chunk.getMaxBlockX(), box.max().getY(), chunk.getMaxBlockZ()));
                if (outside.contains(p)) return null;
                box = box.excluding(p, outside);
            }
        }
        return box;
    }

    public record Neighbor(BlockPos core, ManagedArea maximum, ManagedArea current) {}

    public static List<Neighbor> nearby(IColony colony, ManagedArea preview) {
        int reach = ProsperityConfig.PREVIEW_GAP.get() + 1; // inclusive coordinates, touching faces have no gap
        var near = new ManagedArea(preview.min().offset(-reach, -reach, -reach), preview.max().offset(reach, reach, reach));
        var neighbors = new ArrayList<Neighbor>();
        for (var building : colony.getServerBuildingManager().getBuildings().values()) {
            var state = CoreState.get(building);
            if (state == null || state.area == null || !(AbstractCore.of(building) instanceof FacilityCore facility)) continue;
            // Reject distant facilities before checking claims. A manual area can be much smaller than its maximum.
            var pos = facility.position();
            if (!near.intersects(bounds(pos, facility.residence(), building.getMaxBuildingLevel()))) continue;
            var maximum = facility.maximum();
            if (maximum != null && near.intersects(maximum)) neighbors.add(new Neighbor(pos, maximum, state.area));
        }
        return List.copyOf(neighbors);
    }

    public List<ManagedArea> obstacles(ManagedArea maximum) {
        return obstacles(colony(), building, maximum);
    }

    private static List<ManagedArea> obstacles(IColony colony, IBuilding building, ManagedArea maximum) {
        var result = new ArrayList<ManagedArea>();
        for (var other : colony.getServerBuildingManager().getBuildings().values()) {
            if (other == building || other instanceof IRSComponent) continue;
            var state = CoreState.get(other);
            var box = state != null && state.area != null ? state.area : ManagedArea.between(other.getPosition(), other.getPosition());
            if (box.intersects(maximum)) result.add(box);
        }
        result.sort(Comparator.comparing(ManagedArea::min));
        return result;
    }

    /** A new placement and an existing automatic area must make identical cuts. */
    public static ManagedArea fit(IColony colony, IBuilding self, BlockPos pos, ManagedArea box) {
        for (var obstacle : obstacles(colony, self, box)) box = box.excluding(pos, obstacle);
        return box;
    }

    /** Reconcile on placement, level change and periodic maintenance, even when the area has not changed. */
    public void reconcile() {
        var maximum = limit();
        if (maximum != null) {
            var box = state.manual && state.area != null ? maximum.intersection(state.area) : maximum;
            setArea(fit(colony(), building, position(), box), state.manual);
        }
        if (residence()) HousingRules.scan(this);
        if (state.area != null) room();
    }

    /** Share a short-lived result between viewers and the staggered facility maintenance pass. */
    public RoomReport room() {
        long now = world.getGameTime();
        if (state.report == null || now - state.roomScanTick >= 20) {
            state.report = RoomScanner.inspect(world, position(), state.area);
            state.roomScanTick = now;
        }
        return state.report;
    }

    public boolean selectArea(ManagedArea box) {
        var maximum = limit();
        if (maximum == null || !maximum.contains(box) || !box.contains(position())
                || obstacles(maximum).stream().anyMatch(box::intersects)) return false;
        setArea(box, true);
        if (residence()) HousingRules.scan(this);
        return true;
    }

    private void setArea(ManagedArea area, boolean manual) {
        if (!area.equals(state.area) || state.manual != manual) {
            state.area = area;
            state.report = null;
            state.manual = manual;
            changed();
        }
        var corners = building.getCorners();
        if (!corners.getA().equals(area.min()) || !corners.getB().equals(area.max())) {
            building.setCorners(area.min(), area.max());
            building.markDirty();
        }
    }
}
