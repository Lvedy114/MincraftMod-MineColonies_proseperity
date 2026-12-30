package io.github.lvedy114.minecolonies.prosperity.compat.minecolonies;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.blocks.interfaces.IRSComponentBlock;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IRSComponent;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.configuration.ServerConfiguration;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.core.blocks.huts.BlockHutTownHall;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBuilder;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.core.CoreState;
import io.github.lvedy114.minecolonies.prosperity.core.FacilityCore;
import io.github.lvedy114.minecolonies.prosperity.core.SettlementTypes;
import io.github.lvedy114.minecolonies.prosperity.upgrade.BuilderSupplies;
import io.github.lvedy114.minecolonies.prosperity.upgrade.Upgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Native colony lookup, building admission and ongoing maintenance of attached cores. */
public final class ColonyLink {
    private ColonyLink() {}

    public interface TypedColony {
        ResourceLocation prosperity$type();
        void prosperity$found(ResourceLocation type);
    }

    public static ResourceLocation type(IColony colony) {
        return colony instanceof TypedColony typed ? typed.prosperity$type() : null;
    }

    public static boolean hut(Block block) {
        return block instanceof AbstractBlockHut<?> && !(block instanceof IRSComponentBlock);
    }

    public static IColony at(ServerLevel world, BlockPos pos) {
        if (!world.isLoaded(pos)) return null;
        var manager = IColonyManager.getInstance();
        var claim = manager.getClaimData(world.dimension(), new ChunkPos(pos));
        return claim == null || claim.getOwningColony() <= 0 ? null : manager.getColonyByWorld(claim.getOwningColony(), world);
    }

    public static AbstractCore core(ServerLevel world, BlockPos pos) {
        var colony = at(world, pos);
        if (type(colony) == null) return null;
        var core = AbstractCore.of(colony.getServerBuildingManager().getBuilding(pos));
        return core != null && core.tile() != null ? core : null;
    }

    public static boolean owner(IColony colony, ServerPlayer player) {
        return player.getUUID().equals(colony.getPermissions().getOwner());
    }

    public static boolean allowed(IColony colony, AbstractBlockHut<?> block, BlockPos pos) {
        var town = SettlementTypes.town(type(colony));
        if (town == null) return false;
        var manager = colony.getServerBuildingManager();
        if (block instanceof BlockHutTownHall)
            return !manager.hasTownHall() && pos.equals(colony.getCenter());
        if (!manager.hasTownHall() || town.find(block) == null
                || !(colony.getWorld() instanceof ServerLevel world) || at(world, pos) != colony) return false;
        for (var building : manager.getBuildings().values()) {
            if (building instanceof IRSComponent) continue;
            var state = CoreState.get(building);
            if (building.getPosition().equals(pos) || state != null && state.area != null && state.area.contains(pos))
                return false;
        }
        return true;
    }

    public static boolean check(ServerPlayer player, AbstractBlockHut<?> block, BlockPos pos) {
        var world = player.serverLevel();
        if (!world.isLoaded(pos) || !world.getWorldBorder().isWithinBounds(pos)
                || !world.mayInteract(player, pos)) return false;
        var config = IMinecoloniesAPI.getInstance().getConfig().getServer();
        if (!config.allowOtherDimColonies.get() && !WorldUtil.isOverworldType(world)) return fail(player, "dimension");
        var colony = at(world, pos);
        if (colony == null) {
            if (!(block instanceof BlockHutTownHall)) return fail(player, "no_land");
            return checkFounding(player, pos, config);
        }
        if (!colony.getPermissions().hasPermission(player, Action.PLACE_HUTS)) return fail(player, "denied");
        // RegistrationMixin also enforces allowed() for other placement tools. Avoid scanning every building twice.
        if (type(colony) != null && colony.getServerBuildingManager().canPlaceAt(block, pos, player)) return true;
        if (!allowed(colony, block, pos)) {
            var town = SettlementTypes.town(type(colony));
            return fail(player, town == null || town.find(block) == null ? "not_allowed" : "occupied");
        }
        return false;
    }

    private static boolean checkFounding(ServerPlayer player, BlockPos pos, ServerConfiguration config) {
        var world = player.serverLevel();
        var spawn = world.getSharedSpawnPos();
        double distance = Math.hypot(pos.getX() - spawn.getX(), pos.getZ() - spawn.getZ());
        if (distance < config.minDistanceFromWorldSpawn.get() || distance > config.maxDistanceFromWorldSpawn.get())
            return fail(player, "spawn_distance");
        // Upstream can return early on the first unclaimed chunk. Check the entire footprint as well.
        var manager = IColonyManager.getInstance();
        int radius = config.initialColonySize.get();
        var center = new ChunkPos(pos);
        for (int x = center.x - radius; x <= center.x + radius; x++) {
            for (int z = center.z - radius; z <= center.z + radius; z++) {
                var claim = manager.getClaimData(world.dimension(), new ChunkPos(x, z));
                if (claim != null && claim.getOwningColony() > 0) return fail(player, "too_close");
            }
        }
        return manager.isFarEnoughFromColonies(world, pos) || fail(player, "too_close");
    }

    private static boolean fail(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.translatable("prosperity." + reason), true);
        return false;
    }

    public static void attach(IBuilding building) {
        var town = SettlementTypes.town(type(building.getColony()));
        if (town == null || CoreState.get(building) != null) return;
        var block = building.getBuildingType().getBuildingBlock();
        if (!(block instanceof AbstractBlockHut<?> hut) || !hut(block)) return;
        var facility = town.find(hut);
        if (block != ModBlocks.blockHutTownHall && facility == null) return;
        var state = new CoreState(facility == null ? town.id() : facility.id(), facility == null ? null : facility.category());
        ((CoreState.Access) building).prosperity$attach(state);
        building.setCorners(building.getPosition(), building.getPosition());
        var core = AbstractCore.of(building);
        if (core instanceof FacilityCore f) {
            state.area = ManagedArea.between(core.position(), core.position());
            f.reconcile();
        }
        building.markDirty();
    }

    private static final int SCAN_GROUPS = 5;

    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world)) return;
        ColonyFounding.flush(world);
        // Supply checks run once per second. Spread room scans across five groups.
        long now = world.getGameTime();
        if (now % 20 != 0) return;
        int group = (int) (now / 20 % SCAN_GROUPS);
        for (var colony : IColonyManager.getInstance().getColonies(world)) {
            if (type(colony) == null) continue;
            for (var building : colony.getServerBuildingManager().getBuildings().values()) {
                maintain(building, group);
            }
        }
    }

    private static void maintain(IBuilding building, int group) {
        var state = CoreState.get(building);
        if (state == null) return;
        if (building instanceof BuildingBuilder hut) BuilderSupplies.resumeBlueprint(hut);
        boolean scan = state.area != null && Math.floorMod(building.getPosition().hashCode(), SCAN_GROUPS) == group;
        if (!scan && state.upgrade == 0) return;
        var core = AbstractCore.of(building);
        if (core == null || core.tile() == null) return;
        if (scan && core instanceof FacilityCore facility) facility.reconcile();
        if (state.upgrade != 0) Upgrades.validate(core);
    }
}
