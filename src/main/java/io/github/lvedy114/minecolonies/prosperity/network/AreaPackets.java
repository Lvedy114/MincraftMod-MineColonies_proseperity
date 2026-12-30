package io.github.lvedy114.minecolonies.prosperity.network;

import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.client.AreaSelection;
import io.github.lvedy114.minecolonies.prosperity.client.BuildControls;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class AreaPackets {
    private AreaPackets() {}

    private static final StreamCodec<FriendlyByteBuf, ManagedArea> AREA = StreamCodec.ofMember(ManagedArea::write, ManagedArea::read);

    /** Echo the original snapshot on confirmation so a different core or a concurrent edit cannot be overwritten. */
    public record Snapshot(ResourceLocation dimension, BlockPos core, int settlementId, UUID instance, ManagedArea area) {
        static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Snapshot::dimension, BlockPos.STREAM_CODEC, Snapshot::core,
                ByteBufCodecs.VAR_INT, Snapshot::settlementId, UUIDUtil.STREAM_CODEC, Snapshot::instance,
                AREA, Snapshot::area, Snapshot::new);
    }

    public record Begin(Snapshot original, ManagedArea maximum, ManagedArea limit,
                        List<ManagedArea> obstacles) implements CustomPacketPayload {
        static final Type<Begin> TYPE = new Type<>(MineColoniesProsperity.id("begin_area"));
        static final StreamCodec<FriendlyByteBuf, Begin> CODEC = StreamCodec.composite(
                Snapshot.CODEC, Begin::original, AREA, Begin::maximum, AREA, Begin::limit,
                AREA.apply(ByteBufCodecs.list()), Begin::obstacles, Begin::new);
        @Override public Type<Begin> type() { return TYPE; }
    }

    public record Apply(Snapshot original, ManagedArea requested) implements CustomPacketPayload {
        static final Type<Apply> TYPE = new Type<>(MineColoniesProsperity.id("apply_area"));
        static final StreamCodec<FriendlyByteBuf, Apply> CODEC = StreamCodec.composite(
                Snapshot.CODEC, Apply::original, AREA, Apply::requested, Apply::new);
        @Override public Type<Apply> type() { return TYPE; }
    }

    public record Query(BlockPos pos, boolean area) implements CustomPacketPayload {
        static final Type<Query> TYPE = new Type<>(MineColoniesProsperity.id("query"));
        @Override public Type<Query> type() { return TYPE; }
    }

    public record CancelHouse(BlockPos pos, UUID instance, int order) implements CustomPacketPayload {
        static final Type<CancelHouse> TYPE = new Type<>(MineColoniesProsperity.id("cancel_house"));
        @Override public Type<CancelHouse> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("14");
        AreaVisibility.register(registrar);
        RoomView.register(registrar);
        CorePlacement.register(registrar);
        OpenHelper.register(registrar);
        registrar.playToServer(CancelHouse.TYPE, StreamCodec.composite(
                BlockPos.STREAM_CODEC, CancelHouse::pos, UUIDUtil.STREAM_CODEC, CancelHouse::instance,
                ByteBufCodecs.VAR_INT, CancelHouse::order, CancelHouse::new),
                (p, ctx) -> CoreActions.cancelHouse((ServerPlayer) ctx.player(), p));
        registrar.playToServer(Query.TYPE, StreamCodec.composite(
                BlockPos.STREAM_CODEC, Query::pos, ByteBufCodecs.BOOL, Query::area, Query::new), (packet, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            if (!packet.area()) AreaVisibility.sync(player);
            var reply = packet.area() ? CoreActions.beginArea(player, packet.pos()) : CoreActions.inspect(player, packet.pos());
            if (reply != null) ctx.reply(reply);
            else player.displayClientMessage(Component.translatable(
                    packet.area() ? "prosperity.area_rejected" : "prosperity.inactive"), true);
        });
        registrar.playToClient(CoreView.TYPE, StreamCodec.ofMember(CoreView::write, CoreView::read),
                (view, ctx) -> BuildControls.receive(view));

        registrar.playToClient(Begin.TYPE, Begin.CODEC,
                (packet, ctx) -> AreaSelection.begin(packet));
        registrar.playToServer(Apply.TYPE, Apply.CODEC, (packet, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) {
                boolean ok = CoreActions.applyArea(player, packet);
                if (ok) AreaVisibility.sync(player);
                player.displayClientMessage(Component.translatable(
                        ok ? "prosperity.area_saved" : "prosperity.area_rejected"), true);
            }
        });
    }
}
