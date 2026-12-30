package io.github.lvedy114.minecolonies.prosperity.network;

import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.client.PlacementPreview;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HelperPlacement;
import io.github.lvedy114.minecolonies.prosperity.core.FacilityCore.Neighbor;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record CorePlacement(ResourceLocation town, ResourceLocation block, BlockPos pos,
                            boolean confirm, Direction facing) implements CustomPacketPayload {
    private static final Type<CorePlacement> TYPE = new Type<>(MineColoniesProsperity.id("place"));
    @Override public Type<CorePlacement> type() { return TYPE; }

    public record Bounds(CorePlacement request, ManagedArea maximum, ManagedArea initial,
                         List<Neighbor> neighbors) implements CustomPacketPayload {
        private static final Type<Bounds> TYPE = new Type<>(MineColoniesProsperity.id("bounds"));
        @Override public Type<Bounds> type() { return TYPE; }

        private void write(RegistryFriendlyByteBuf buf) {
            request.write(buf);
            buf.writeNullable(maximum, (out, box) -> box.write(out));
            buf.writeNullable(initial, (out, box) -> box.write(out));
            buf.writeCollection(neighbors, (out, neighbor) -> {
                out.writeBlockPos(neighbor.core());
                neighbor.maximum().write(out);
                neighbor.current().write(out);
            });
        }

        private static Bounds read(RegistryFriendlyByteBuf buf) {
            return new Bounds(CorePlacement.read(buf), buf.readNullable(ManagedArea::read), buf.readNullable(ManagedArea::read),
                    buf.readList(in -> new Neighbor(in.readBlockPos(), ManagedArea.read(in), ManagedArea.read(in))));
        }
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeResourceLocation(town);
        buf.writeResourceLocation(block);
        buf.writeBlockPos(pos);
        buf.writeBoolean(confirm);
        buf.writeEnum(facing);
    }

    private static CorePlacement read(RegistryFriendlyByteBuf buf) {
        return new CorePlacement(buf.readResourceLocation(), buf.readResourceLocation(), buf.readBlockPos(),
                buf.readBoolean(), buf.readEnum(Direction.class));
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Bounds.TYPE, StreamCodec.ofMember(Bounds::write, Bounds::read),
                (bounds, ctx) -> PlacementPreview.receive(bounds));
        registrar.playToServer(TYPE, StreamCodec.ofMember(CorePlacement::write, CorePlacement::read), (request, ctx) -> {
            var player = (ServerPlayer) ctx.player();
            var site = HelperPlacement.prepare(player, request.town, request.block, request.pos, request.facing);
            var maximum = site == null ? null : site.maximum();
            if (!request.confirm) {
                ctx.reply(new Bounds(request, maximum, site == null ? null : site.initial(maximum),
                        site == null ? List.of() : site.nearby(maximum)));
            } else if (maximum != null) {
                site.place();
            } else {
                player.displayClientMessage(Component.translatable("prosperity.blocked_anchor"), true);
            }
        });
    }
}
