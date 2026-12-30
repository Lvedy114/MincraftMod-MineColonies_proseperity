package io.github.lvedy114.minecolonies.prosperity.compat.minecolonies;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.items.component.ColonyId;
import com.minecolonies.api.items.component.HutBlockData;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import com.minecolonies.core.tileentities.TileEntityColonyBuilding;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.config.ProsperityConfig;
import io.github.lvedy114.minecolonies.prosperity.core.BuildingWand;
import io.github.lvedy114.minecolonies.prosperity.core.CoreState;
import io.github.lvedy114.minecolonies.prosperity.core.FacilityCore;
import io.github.lvedy114.minecolonies.prosperity.core.SettlementTypes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** Reuse native placement with a one-block footprint independent of the house design. */
public final class HelperPlacement extends SurvivalHandler {
    private final ResourceLocation type;
    private final AbstractBlockHut<?> hut;
    private final BlockPos pos;
    private final IColony colony;
    private final ServerPlayer player;
    private final Direction facing;

    private HelperPlacement(ServerPlayer player, ResourceLocation type, AbstractBlockHut<?> hut,
                            BlockPos pos, Direction facing, IColony colony) {
        this.player = player;
        this.type = type;
        this.hut = hut;
        this.pos = pos;
        this.facing = facing;
        this.colony = colony;
    }

    /** Resolve afresh on each preview and confirmation. Never retain this object across server ticks. */
    public static HelperPlacement prepare(ServerPlayer player, ResourceLocation type, ResourceLocation block,
                                          BlockPos pos, Direction facing) {
        var world = player.serverLevel();
        var town = SettlementTypes.town(type);
        if (!player.isAlive() || player.isSpectator() || !facing.getAxis().isHorizontal()
                || !pos.closerToCenterThan(player.position(), 96) || !world.isLoaded(pos)
                || town == null) return null;
        if (!(BuiltInRegistries.BLOCK.get(block) instanceof AbstractBlockHut<?> hut)
                || !ColonyLink.hut(hut) || !BuildingWand.holding(player)
                || hut != ModBlocks.blockHutTownHall && town.find(hut) == null) return null;

        var colony = ColonyLink.at(world, pos);
        if (colony == null) {
            if (hut != ModBlocks.blockHutTownHall) return null;
        } else if (!type.equals(ColonyLink.type(colony))
                || !colony.getPermissions().hasPermission(player, Action.PLACE_HUTS)) return null;
        return new HelperPlacement(player, type, hut, pos, facing, colony);
    }

    // Even a blocked anchor needs the neighboring outlines so the player can move out of the conflict.
    private boolean replaceable() {
        var world = player.serverLevel();
        var state = world.getBlockState(pos);
        return state.canBeReplaced() && !state.hasBlockEntity() && state.getDestroySpeed(world, pos) >= 0;
    }

    public boolean validAnchor() {
        return replaceable() && (colony == null || ColonyLink.allowed(colony, hut, pos));
    }

    public List<FacilityCore.Neighbor> nearby(ManagedArea maximum) {
        if (maximum == null || colony == null || hut == ModBlocks.blockHutTownHall) return List.of();
        return FacilityCore.nearby(colony, maximum);
    }

    public ManagedArea maximum() {
        if (hut == ModBlocks.blockHutTownHall) return ManagedArea.between(pos, pos);
        return FacilityCore.maximum(colony, pos, hut == ModBlocks.blockHutHome, ProsperityConfig.MAX_LEVEL);
    }

    public ManagedArea initial(ManagedArea maximum) {
        if (maximum == null || !validAnchor()) return null;
        if (hut == ModBlocks.blockHutTownHall) return maximum;
        var initial = FacilityCore.maximum(colony, pos, hut == ModBlocks.blockHutHome, 0);
        return initial == null ? null : FacilityCore.fit(colony, null, pos, initial);
    }

    public void place() {
        if (!replaceable()) {
            player.displayClientMessage(Component.translatable("prosperity.blocked_anchor"), true);
            return;
        }
        if (!ColonyLink.check(player, hut, pos) || !hasItem()) return;
        var world = player.serverLevel();
        var bp = new Blueprint((short) 1, (short) 1, (short) 1, world.registryAccess());
        bp.addBlockState(BlockPos.ZERO, BuildingWand.placementState(hut, facing));
        bp.setCachePrimaryOffset(BlockPos.ZERO);
        // The native handler requires style metadata, but never loads this template for a core.
        var pack = StructurePacks.hasPack(Constants.DEFAULT_STYLE) ? Constants.DEFAULT_STYLE : "Caledonia";
        if (!StructurePacks.hasPack(pack)) {
            player.displayClientMessage(Component.translatable("prosperity.unavailable_pack"), true);
            return;
        }
        var name = hut.getBuildingEntry().getRegistryName().getPath();
        super.handle(bp, pack, "fundamentals/" + name + "1.blueprint", false, world, player, pos, RotationMirror.NONE);
    }

    private boolean hasItem() {
        int slot = InventoryUtils.findFirstSlotInItemHandlerWith(new InvWrapper(player.getInventory()), hut);
        if (slot < 0) {
            if (player.isCreative()) return true;
            player.displayClientMessage(Component.translatable("prosperity.need_hut", hut.getName()), true);
            return false;
        }
        var stack = player.getInventory().getItem(slot);
        var bound = ColonyId.readFromItemStack(stack);
        var packed = HutBlockData.readFromItemStack(stack);
        if (packed != null && (packed.level() > 0 || packed.pastable()) || bound.hasColonyId()
                && (colony == null || bound.id() != colony.getID() || bound.dimension() != player.level().dimension())) {
            player.displayClientMessage(Component.translatable("prosperity.not_allowed"), true);
            return false;
        }
        return true;
    }

    public boolean shouldCharge() {
        return registered() && !player.isCreative();
    }

    private boolean registered() {
        var world = player.serverLevel();
        if (!(world.getBlockEntity(pos) instanceof TileEntityColonyBuilding tile)) return false;
        if (tile.getBlockState().is(ModBlocks.blockHutTownHall) && tile.getBuilding() == null)
            return ColonyFounding.markHall(player, tile, type);
        return CoreState.get(tile.getBuilding()) != null;
    }
}
