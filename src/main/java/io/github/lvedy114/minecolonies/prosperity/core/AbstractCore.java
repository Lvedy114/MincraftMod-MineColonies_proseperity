package io.github.lvedy114.minecolonies.prosperity.core;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.core.tileentities.TileEntityColonyBuilding;
import io.github.lvedy114.minecolonies.prosperity.api.core.Core;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Short-lived adapter. Never retain a world, tile or building in saved data. */
public abstract sealed class AbstractCore implements Core permits FacilityCore, SettlementCore {
    public final IBuilding building;
    public final CoreState state;
    public final ServerLevel world;

    protected AbstractCore(IBuilding building, CoreState state) {
        this.building = building;
        this.state = state;
        this.world = (ServerLevel) building.getColony().getWorld();
    }

    public static AbstractCore of(IBuilding building) {
        var state = CoreState.get(building);
        if (state == null || !(building.getColony().getWorld() instanceof ServerLevel)) return null;
        return building.getBuildingType() == ModBuildings.townHall.get()
                ? new SettlementCore(building, state) : new FacilityCore(building, state);
    }

    public final BlockPos position() { return building.getPosition(); }
    public final int level() { return building.getBuildingLevel(); }
    public final int settlementId() { return colony().getID(); }
    public final ResourceLocation typeId() { return state.type; }
    public final IColony colony() { return building.getColony(); }
    public final boolean residence() { return building.getBuildingType() == ModBuildings.home.get(); }
    public final int townLevel() {
        var hall = colony().getServerBuildingManager().getTownHall();
        return hall == null ? 0 : hall.getBuildingLevel();
    }
    public final TileEntityColonyBuilding tile() {
        return world.isLoaded(position()) && world.getBlockEntity(position()) instanceof TileEntityColonyBuilding hut
                && hut.getBuilding() == building && building.isMatchingBlock(hut.getBlockState().getBlock())
                ? hut : null;
    }
    public final void changed() { building.markDirty(); colony().markDirty(); }
}
