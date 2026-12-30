package io.github.lvedy114.minecolonies.prosperity.compat.minecolonies;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.core.network.messages.server.GetColonyInfoMessage;
import com.minecolonies.core.tileentities.TileEntityColonyBuilding;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.core.SettlementTypes;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Keep the selected town type and founder on the native hall until the covenant is signed. */
public final class ColonyFounding {
    private ColonyFounding() {}

    private record Placement(ServerPlayer player, TileEntityColonyBuilding tile) {}
    private static final Map<ServerLevel, Map<BlockPos, Placement>> PENDING = new HashMap<>();

    public static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel world)
                || !event.getPlacedBlock().is(ModBlocks.blockHutTownHall)
                || !(world.getBlockEntity(event.getPos()) instanceof TileEntityColonyBuilding tile)) return;
        var pos = event.getPos().immutable();
        if (tile.getBuilding() != null) return;
        var queue = PENDING.computeIfAbsent(world, ignored -> new LinkedHashMap<>());
        queue.putIfAbsent(pos, new Placement(player, tile));
    }

    private static final String TOWN = MineColoniesProsperity.MOD_ID + ":town";
    private static final String FOUNDER = MineColoniesProsperity.MOD_ID + ":founder";

    static boolean markHall(ServerPlayer player, TileEntityColonyBuilding tile, ResourceLocation type) {
        if (SettlementTypes.town(type) == null) return false;
        var tag = tile.getPersistentData();
        tag.putString(TOWN, type.toString());
        tag.putUUID(FOUNDER, player.getUUID());
        tile.setChanged();
        return true;
    }

    public static ResourceLocation hallType(TileEntityColonyBuilding tile) {
        var tag = tile.getPersistentData();
        return tag.contains(TOWN) ? ResourceLocation.tryParse(tag.getString(TOWN)) : SettlementTypes.DEFAULT;
    }

    public static boolean canSign(ServerPlayer player, BlockPos pos) {
        var world = player.serverLevel();
        if (!world.isLoaded(pos) || !world.getBlockState(pos).is(ModBlocks.blockHutTownHall)
                || !(world.getBlockEntity(pos) instanceof TileEntityColonyBuilding tile) || tile.getBuilding() != null
                || SettlementTypes.town(hallType(tile)) == null || ColonyLink.at(world, pos) != null) return false;
        var tag = tile.getPersistentData();
        return (!tag.hasUUID(FOUNDER) || player.getUUID().equals(tag.getUUID(FOUNDER)))
                && ColonyLink.check(player, ModBlocks.blockHutTownHall, pos);
    }

    /** Adopt colonies founded by other native entry points. */
    public static void created(ColonyCreatedModEvent event) {
        var colony = event.getColony();
        if (ColonyLink.type(colony) != null || !(colony instanceof ColonyLink.TypedColony typed) || !(colony.getWorld() instanceof ServerLevel)) return;
        var hall = colony.getServerBuildingManager().getTownHall();
        if (hall == null || SettlementTypes.town(SettlementTypes.DEFAULT) == null) return;
        typed.prosperity$found(SettlementTypes.DEFAULT);
        ColonyLink.attach(hall);
        colony.markDirty();
    }

    // NeoForge may roll back a placement after useOn. Open the covenant only for the surviving tile.
    static void flush(ServerLevel world) {
        var queue = PENDING.remove(world);
        if (queue != null) queue.forEach((pos, attempt) -> {
            if (!world.isLoaded(pos) || world.getBlockEntity(pos) != attempt.tile || attempt.tile.getBuilding() != null) return;
            if (attempt.player.serverLevel() != world || !attempt.player.isAlive()) return;
            if (!attempt.tile.getPersistentData().contains(TOWN)) markHall(attempt.player, attempt.tile, SettlementTypes.DEFAULT);
            if (canSign(attempt.player, pos)) new FoundingInfo(pos).open(attempt.player);
        });
    }

    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel world) PENDING.remove(world);
    }

    private static final class FoundingInfo extends GetColonyInfoMessage {
        FoundingInfo(BlockPos pos) { super(pos); }
        void open(ServerPlayer player) { onExecute(null, player); }
    }
}
