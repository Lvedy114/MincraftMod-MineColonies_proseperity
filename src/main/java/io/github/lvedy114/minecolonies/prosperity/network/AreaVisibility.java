package io.github.lvedy114.minecolonies.prosperity.network;

import com.minecolonies.api.colony.permissions.Action;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.client.AreaOverlay;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import io.github.lvedy114.minecolonies.prosperity.core.FacilityCore;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Save only the player's choices. Rebuild geometry from loaded, accessible cores. */
public final class AreaVisibility {
    private AreaVisibility() {}
    private static final Map<ServerPlayer, Update> sent = new WeakHashMap<>();

    public record SetVisible(BlockPos pos, UUID instance, boolean visible) implements CustomPacketPayload {
        static final Type<SetVisible> TYPE = new Type<>(MineColoniesProsperity.id("set_visible"));
        @Override public Type<SetVisible> type() { return TYPE; }
    }

    public record Highlight(BlockPos pos, UUID instance, ManagedArea area, ManagedArea maximum) {}
    private record Update(ResourceLocation dimension, List<Highlight> entries) implements CustomPacketPayload {
        static final Type<Update> TYPE = new Type<>(MineColoniesProsperity.id("visible_areas"));
        @Override public Type<Update> type() { return TYPE; }
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playToServer(SetVisible.TYPE, StreamCodec.composite(
                BlockPos.STREAM_CODEC, SetVisible::pos, UUIDUtil.STREAM_CODEC, SetVisible::instance,
                ByteBufCodecs.BOOL, SetVisible::visible, SetVisible::new),
                (packet, ctx) -> set((ServerPlayer) ctx.player(), packet));
        registrar.playToClient(Update.TYPE, StreamCodec.of((buf, packet) -> {
            buf.writeResourceLocation(packet.dimension);
            buf.writeCollection(packet.entries, (out, h) -> {
                out.writeBlockPos(h.pos);
                out.writeUUID(h.instance);
                h.area.write(out);
                h.maximum.write(out);
            });
        }, buf -> new Update(buf.readResourceLocation(), buf.readList(in ->
                new Highlight(in.readBlockPos(), in.readUUID(), ManagedArea.read(in), ManagedArea.read(in))))),
                (packet, ctx) -> AreaOverlay.receive(packet.dimension, packet.entries));
    }

    private static String key(ServerPlayer player) {
        return MineColoniesProsperity.MOD_ID + ":areas/" + player.level().dimension().location();
    }

    private static void set(ServerPlayer player, SetVisible packet) {
        if (!(CoreActions.accessible(player, packet.pos) instanceof FacilityCore core)
                || !core.state.instance.equals(packet.instance)) return;
        var data = player.getPersistentData();
        var saved = data.getCompound(Player.PERSISTED_NBT_TAG);
        var entries = saved.getList(key(player), Tag.TAG_COMPOUND);
        entries.removeIf(t -> ((CompoundTag) t).getLong("Pos") == packet.pos.asLong());
        if (packet.visible) {
            var entry = new CompoundTag();
            entry.putLong("Pos", packet.pos.asLong());
            entry.putUUID("Instance", packet.instance);
            entries.add(entry);
        }
        saved.put(key(player), entries);
        data.put(Player.PERSISTED_NBT_TAG, saved);
        sync(player);
    }

    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sent.remove(player);
    }

    public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) sync(player);
    }

    static void sync(ServerPlayer player) {
        var world = player.serverLevel();
        var entries = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(key(player), Tag.TAG_COMPOUND);
        if (entries.isEmpty() && !sent.containsKey(player)) return;
        var visible = new ArrayList<Highlight>();
        for (int i = entries.size() - 1; i >= 0; i--) {
            var entry = entries.getCompound(i);
            var pos = BlockPos.of(entry.getLong("Pos"));
            if (!world.isLoaded(pos)) continue;
            var core = ColonyLink.core(world, pos);
            if (core == null) {
                if (!ColonyLink.hut(world.getBlockState(pos).getBlock())) entries.remove(i);
                continue;
            }
            if (!(core instanceof FacilityCore facility) || !entry.hasUUID("Instance")
                    || !core.state.instance.equals(entry.getUUID("Instance"))) {
                entries.remove(i);
                continue;
            }
            if (!core.colony().getPermissions().hasPermission(player, Action.ACCESS_HUTS)) continue;
            var maximum = facility.maximum();
            if (maximum != null && core.state.area != null)
                visible.add(new Highlight(pos, core.state.instance, core.state.area, maximum));
        }
        var update = new Update(world.dimension().location(), visible);
        var previous = entries.isEmpty() ? sent.remove(player) : sent.put(player, update);
        if (update.equals(previous)) return;
        PacketDistributor.sendToPlayer(player, update);
    }
}
