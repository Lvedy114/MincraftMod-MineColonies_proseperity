package io.github.lvedy114.minecolonies.prosperity.network;

import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.client.BuildControls;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Requested only while the room page is visible. Open rooms include one suspected gap. */
public record RoomView(UUID instance, RoomReport report) implements CustomPacketPayload {
    private static final Type<RoomView> TYPE = new Type<>(MineColoniesProsperity.id("room"));
    @Override public Type<RoomView> type() { return TYPE; }

    public record Request(BlockPos pos, UUID instance) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<>(MineColoniesProsperity.id("query_room"));
        @Override public Type<Request> type() { return TYPE; }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeUUID(instance);
        buf.writeNullable(report, (out, room) -> {
            out.writeEnum(room.state());
            out.writeCollection(room.entries(), RoomView::writeEntry);
            out.writeNullable(room.gap(), (b, pos) -> b.writeBlockPos(pos));
        });
    }

    private static void writeEntry(FriendlyByteBuf buf, RoomReport.Entry row) {
        buf.writeEnum(row.part());
        buf.writeResourceLocation(BuiltInRegistries.BLOCK.getKey(row.block()));
        buf.writeVarInt(row.count());
        buf.writeMap(row.scores(), FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeVarInt);
    }

    private static RoomReport.Entry readEntry(FriendlyByteBuf buf) {
        return new RoomReport.Entry(buf.readEnum(RoomReport.Part.class),
                BuiltInRegistries.BLOCK.get(buf.readResourceLocation()), buf.readVarInt(),
                buf.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readVarInt));
    }

    static RoomView read(FriendlyByteBuf buf) {
        return new RoomView(buf.readUUID(), buf.readNullable(in ->
                new RoomReport(in.readEnum(RoomReport.State.class), in.readList(RoomView::readEntry), in.readNullable(b -> b.readBlockPos()))));
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Request.TYPE, StreamCodec.composite(
                BlockPos.STREAM_CODEC, Request::pos, UUIDUtil.STREAM_CODEC, Request::instance, Request::new), (request, ctx) ->
                ctx.reply(new RoomView(request.instance(), CoreActions.room((ServerPlayer) ctx.player(), request))));
        registrar.playToClient(TYPE, StreamCodec.ofMember(RoomView::write, RoomView::read),
                (view, ctx) -> BuildControls.receive(view));
    }
}
