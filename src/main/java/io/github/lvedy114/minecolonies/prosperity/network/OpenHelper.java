package io.github.lvedy114.minecolonies.prosperity.network;

import com.minecolonies.api.blocks.ModBlocks;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.client.CoreTool;
import io.github.lvedy114.minecolonies.prosperity.core.SettlementTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record OpenHelper(BlockPos origin, List<Option> towns) implements CustomPacketPayload {
    private static final Type<OpenHelper> TYPE = new Type<>(MineColoniesProsperity.id("open_helper"));
    @Override public Type<OpenHelper> type() { return TYPE; }

    public record Entry(ResourceLocation block, ResourceLocation category, ResourceLocation name) {
        private static void write(FriendlyByteBuf buf, Entry entry) {
            buf.writeResourceLocation(entry.block());
            buf.writeResourceLocation(entry.category());
            buf.writeResourceLocation(entry.name());
        }

        private static Entry read(FriendlyByteBuf buf) {
            return new Entry(buf.readResourceLocation(), buf.readResourceLocation(), buf.readResourceLocation());
        }
    }

    public record Option(ResourceLocation town, List<Entry> buildings) {}

    public static void send(ServerPlayer player, BlockPos origin) {
        var choices = new ArrayList<Option>();
        for (var town : SettlementTypes.all()) {
            var entries = new ArrayList<Entry>();
            var hall = BuiltInRegistries.BLOCK.getKey(ModBlocks.blockHutTownHall);
            entries.add(new Entry(hall, SettlementTypes.DEFAULT, town.id()));
            for (var facility : town.facilities()) {
                entries.add(new Entry(BuiltInRegistries.BLOCK.getKey(facility.block()), facility.category(), facility.id()));
            }
            var choice = new Option(town.id(), List.copyOf(entries));
            if (town.id().equals(SettlementTypes.DEFAULT)) choices.addFirst(choice);
            else choices.add(choice);
        }
        if (choices.isEmpty()) player.displayClientMessage(Component.translatable("prosperity.not_allowed"), true);
        else PacketDistributor.sendToPlayer(player, new OpenHelper(origin, choices));
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeNullable(origin, (b, pos) -> b.writeBlockPos(pos));
        buf.writeCollection(towns, (b, option) -> {
            b.writeResourceLocation(option.town());
            b.writeCollection(option.buildings(), Entry::write);
        });
    }

    private static OpenHelper read(FriendlyByteBuf buf) {
        return new OpenHelper(buf.readNullable(b -> b.readBlockPos()),
                buf.readList(b -> new Option(b.readResourceLocation(), b.readList(Entry::read))));
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, StreamCodec.ofMember(OpenHelper::write, OpenHelper::read),
                (packet, ctx) -> CoreTool.open(packet));
    }
}
