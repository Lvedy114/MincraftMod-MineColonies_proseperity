package io.github.lvedy114.minecolonies.prosperity.housing;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.config.ProsperityConfig;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class HousingRules {
    public static int capacity(IBuilding building) {
        if (building.getBuildingType() != ModBuildings.home.get() || building.getBuildingLevel() < 1) return 0;
        return Math.min(ProsperityConfig.beds(building.getBuildingLevel()),
                building.getModule(BuildingModules.BED).getRegisteredBlocks().size());
    }

    public static void scan(AbstractCore house) {
        var area = house.state.area;
        if (area == null) return;
        var scan = new HousingRules(house.world, area, house.building.getModule(BuildingModules.BED).getRegisteredBlocks());
        scan.collect();
        scan.apply(house);
    }

    private final ServerLevel world;
    private final ManagedArea area;
    private final Set<BlockPos> registered;
    private final Set<BlockPos> found = new HashSet<>();

    private HousingRules(ServerLevel world, ManagedArea area, Collection<BlockPos> beds) {
        this.world = world;
        this.area = area;
        this.registered = new HashSet<>(beds);
    }

    private void collect() {
        // Retain previously verified beds while either half is in an unloaded chunk.
        for (var bed : registered) {
            if (area.contains(bed) && !world.isLoaded(bed)) found.add(bed);
        }
        var min = area.min();
        var max = area.max();
        for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                var chunk = world.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (int y = min.getY() >> 4; y <= max.getY() >> 4; y++) {
                    scanSection(chunk.getSection(world.getSectionIndexFromSectionY(y)), x * 16, y * 16, z * 16);
                }
            }
        }
    }

    private void scanSection(LevelChunkSection section, int x, int y, int z) {
        if (section.hasOnlyAir() || !section.maybeHas(state -> state.getBlock() instanceof BedBlock)) return;
        var min = area.min();
        var max = area.max();
        for (var pos : BlockPos.betweenClosed(
                Math.max(min.getX(), x), Math.max(min.getY(), y), Math.max(min.getZ(), z),
                Math.min(max.getX(), x + 15), Math.min(max.getY(), y + 15), Math.min(max.getZ(), z + 15))) {
            var state = section.getBlockState(pos.getX() - x, pos.getY() - y, pos.getZ() - z);
            if (state.getBlock() instanceof BedBlock && validBed(pos, state)) found.add(pos.immutable());
        }
    }

    private boolean validBed(BlockPos pos, BlockState head) {
        if (head.getValue(BedBlock.PART) != BedPart.HEAD) return false;
        var facing = head.getValue(BedBlock.FACING);
        var foot = pos.relative(facing.getOpposite());
        if (!world.isLoaded(foot)) return registered.contains(pos);
        var other = world.getBlockState(foot);
        return other.is(head.getBlock()) && other.getValue(BedBlock.PART) == BedPart.FOOT
                && other.getValue(BedBlock.FACING) == facing;
    }

    private void apply(AbstractCore house) {
        if (!registered.equals(found)) {
            var module = house.building.getModule(BuildingModules.BED);
            for (var pos : registered) if (!found.contains(pos)) module.removeBed(pos);
            for (var pos : found) if (!registered.contains(pos)) module.onBlockPlacedInBuilding(world.getBlockState(pos), pos, world);
            house.changed();
            house.colony().getCitizenManager().calculateMaxCitizens();
        }
        var living = house.building.getModule(BuildingModules.LIVING);
        var residents = living.getAssignedCitizen();
        for (int i = capacity(house.building); i < residents.size(); i++) living.removeCitizen(residents.get(i));
    }
}
