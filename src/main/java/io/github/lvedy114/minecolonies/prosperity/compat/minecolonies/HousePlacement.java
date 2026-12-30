package io.github.lvedy114.minecolonies.prosperity.compat.minecolonies;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.ISurvivalBlueprintHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.core.colony.workorders.WorkOrderDecoration;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.core.BuildingWand;
import io.github.lvedy114.minecolonies.prosperity.core.CoreState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public final class HousePlacement implements ISurvivalBlueprintHandler {
    public static final String ID = "minecolonies_prosperity/house";
    public Component getDisplayName() { return Component.translatable("prosperity.houses"); }
    public String getId() { return ID; }

    @Override @OnlyIn(Dist.CLIENT)
    public boolean canHandle(Blueprint bp, ClientLevel world, Player player, BlockPos pos, RotationMirror rotation) {
        return false;
    }

    public static boolean template(Blueprint bp) {
        return bp != null && ColonyLink.hut(bp.getBlockState(bp.getPrimaryBlockOffset()).getBlock());
    }

    public static WorkOrderDecoration active(AbstractCore core) {
        if (core.state.house == 0) return null;
        var order = core.colony().getWorkManager().getWorkOrder(core.state.house);
        if (order instanceof WorkOrderDecoration house && core.position().equals(order.getLocation())) return house;
        // A native completion or cancellation can remove the decoration order without calling cancel().
        core.state.house = 0;
        core.changed();
        return null;
    }

    public static void cancel(AbstractCore core) {
        var order = active(core);
        if (order == null) return;
        core.colony().getWorkManager().removeWorkOrder(order);
        core.state.house = 0;
        core.changed();
    }

    @Override public void handle(Blueprint bp, String pack, String path, boolean local, Level world,
                                Player user, BlockPos pos, RotationMirror rotation) {
        if (!(user instanceof ServerPlayer player) || player.serverLevel() != world || player.isSpectator()
                || !player.isAlive() || !BuildingWand.holding(player)) return;
        var core = ColonyLink.core(player.serverLevel(), pos);
        if (local || !StructurePacks.hasPack(pack) || !template(bp) || core == null
                || !ColonyLink.owner(core.colony(), player) || !core.colony().getPermissions().hasPermission(player, Action.MANAGE_HUTS)
                || !world.mayInteract(player, pos)) {
            player.displayClientMessage(Component.translatable("prosperity.align"), true);
            return;
        }
        bp.setRotationMirror(rotation, world);
        if (overlapsOtherCore(core, bp)) {
            player.displayClientMessage(Component.translatable("prosperity.house_overlap"), true);
            return;
        }
        var manager = core.colony().getWorkManager();
        if (core.state.upgrade != 0 || manager.getWorkOrders().values().stream().anyMatch(o -> pos.equals(o.getLocation()))) {
            player.displayClientMessage(Component.translatable("prosperity.busy"), true);
            return;
        }
        // A decoration order keeps the exact selected template level independent of the building level.
        var order = WorkOrderDecoration.create(WorkOrderType.BUILD, pack, path, bp.getFileName(), pos, rotation, 0);
        order.setBlueprint(bp, world);
        manager.addWorkOrder(order, false);
        if (manager.getWorkOrder(order.getID()) != order) return;
        core.state.house = order.getID();
        core.changed();
        player.displayClientMessage(Component.translatable("prosperity.ordered"), true);
    }

    public static ManagedArea footprint(BlockPos anchor, Blueprint bp) {
        var origin = anchor.subtract(bp.getPrimaryBlockOffset());
        return ManagedArea.between(origin, origin.offset(bp.getSizeX() - 1, bp.getSizeY() - 1, bp.getSizeZ() - 1));
    }

    // Check the colony registry so unloaded cores are protected without loading their chunks.
    private static boolean overlapsOtherCore(AbstractCore core, Blueprint bp) {
        var footprint = footprint(core.position(), bp);
        for (var other : core.colony().getServerBuildingManager().getBuildings().values()) {
            if (other != core.building && CoreState.get(other) != null && footprint.contains(other.getPosition())) return true;
        }
        return false;
    }
}
