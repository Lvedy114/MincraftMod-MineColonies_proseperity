package io.github.lvedy114.minecolonies.prosperity.network;

import com.ldtteam.structurize.api.RotationMirror;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HousePlacement;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.core.FacilityCore;
import io.github.lvedy114.minecolonies.prosperity.upgrade.BuilderSupplies;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeRecipes.Recipe;
import io.github.lvedy114.minecolonies.prosperity.upgrade.Upgrades;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Only the information displayed by the native build window. The server retains the actual recipe. */
public record CoreView(BlockPos pos, int settlementId, UUID instance, boolean editable, ManagedArea area, ManagedArea maximum,
                       Action action, boolean enabled, List<Cost> costs, House house) implements CustomPacketPayload {
    static final Type<CoreView> TYPE = new Type<>(MineColoniesProsperity.id("core_update"));
    @Override public Type<CoreView> type() { return TYPE; }

    public enum Action { ACTIVATE, CONFIRM, BUILDING, INSTANT, MAX_LEVEL, CANCEL_HOUSE }
    public record Cost(ResourceLocation item, int required, int missing) {}
    public record House(int id, String pack, String path, RotationMirror rotation) {}

    static CoreView of(AbstractCore core, Recipe recipe, boolean editable, boolean god) {
        var maximum = core instanceof FacilityCore facility ? facility.maximum() : null;
        var order = HousePlacement.active(core);
        if (order != null) {
            var house = new House(order.getID(), order.getStructurePack(), order.getStructurePath(), order.getRotationMirror());
            return new CoreView(core.position(), core.settlementId(), core.state.instance, editable, core.state.area, maximum,
                    Action.CANCEL_HOUSE, editable, List.of(), house);
        }

        var action = upgradeAction(core, god);
        var costs = new ArrayList<Cost>();
        boolean ready = recipe != null && core.townLevel() >= recipe.minSettlement();
        if (recipe != null && action != Action.MAX_LEVEL) {
            var plan = BuilderSupplies.assigned(Upgrades.active(core), recipe);
            for (var line : recipe.materials()) {
                int missing = plan == null ? -1 : plan.missingCount(line);
                costs.add(new Cost(BuiltInRegistries.ITEM.getKey(line.item()), line.count(), missing));
            }
        }
        boolean enabled = switch (action) {
            case INSTANT -> true;
            case ACTIVATE, CONFIRM -> ready;
            default -> false;
        };
        return new CoreView(core.position(), core.settlementId(), core.state.instance, editable, core.state.area, maximum,
                action, editable && enabled, List.copyOf(costs), null);
    }

    private static Action upgradeAction(AbstractCore core, boolean god) {
        if (core.level() >= core.building.getMaxBuildingLevel()) return Action.MAX_LEVEL;
        if (god) return Action.INSTANT;
        if (core.state.upgrade != 0) return Action.BUILDING;
        return core.level() == 0 ? Action.ACTIVATE : Action.CONFIRM;
    }

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(settlementId);
        buf.writeUUID(instance);
        buf.writeBoolean(editable);
        buf.writeNullable(area, (out, box) -> box.write(out));
        buf.writeNullable(maximum, (out, box) -> box.write(out));
        buf.writeEnum(action);
        buf.writeBoolean(enabled);
        buf.writeCollection(costs, (out, cost) -> {
            out.writeResourceLocation(cost.item());
            out.writeVarInt(cost.required());
            out.writeVarInt(cost.missing());
        });
        buf.writeNullable(house, (out, order) -> {
            out.writeVarInt(order.id());
            out.writeUtf(order.pack());
            out.writeUtf(order.path());
            out.writeEnum(order.rotation());
        });
    }

    static CoreView read(RegistryFriendlyByteBuf buf) {
        return new CoreView(buf.readBlockPos(), buf.readVarInt(), buf.readUUID(), buf.readBoolean(),
                buf.readNullable(ManagedArea::read), buf.readNullable(ManagedArea::read), buf.readEnum(Action.class), buf.readBoolean(),
                buf.readList(in -> new Cost(in.readResourceLocation(), in.readVarInt(), in.readVarInt())),
                buf.readNullable(in -> new House(in.readVarInt(), in.readUtf(), in.readUtf(), in.readEnum(RotationMirror.class))));
    }
}
