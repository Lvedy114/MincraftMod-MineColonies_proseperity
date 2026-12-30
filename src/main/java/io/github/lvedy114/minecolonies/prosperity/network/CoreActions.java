package io.github.lvedy114.minecolonies.prosperity.network;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HousePlacement;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.core.FacilityCore;
import io.github.lvedy114.minecolonies.prosperity.upgrade.GodMode;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeRecipes;
import io.github.lvedy114.minecolonies.prosperity.upgrade.Upgrades;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

public final class CoreActions {
    private CoreActions() {}

    // The native BuildRequestMessage has no quote id. Only the latest view on this connection can be used.
    private record Quote(CoreView view, int level, UpgradeRecipes.Recipe recipe) {}
    private static final Map<ServerPlayer, Quote> quotes = new WeakHashMap<>();

    static AbstractCore accessible(ServerPlayer player, BlockPos pos) {
        if (!player.canInteractWithBlock(pos, 4)) return null;
        var core = ColonyLink.core(player.serverLevel(), pos);
        return core != null && core.colony().getPermissions().hasPermission(player, Action.ACCESS_HUTS) ? core : null;
    }

    static RoomReport room(ServerPlayer player, RoomView.Request request) {
        var core = accessible(player, request.pos());
        return core instanceof FacilityCore facility && core.state.area != null && core.state.instance.equals(request.instance())
                ? facility.room() : null;
    }

    static CoreView inspect(ServerPlayer player, BlockPos pos) {
        quotes.remove(player);
        var core = accessible(player, pos);
        if (core == null) return null;
        var recipe = UpgradeRecipes.next(core.typeId(), core.level());
        var view = CoreView.of(core, recipe, ColonyLink.owner(core.colony(), player), GodMode.active(player));
        if (view.editable()) quotes.put(player, new Quote(view, core.level(), recipe));
        return view;
    }

    private static AbstractCore resolve(ServerPlayer player, Quote quote, BlockPos pos) {
        if (quote == null || !pos.equals(quote.view.pos())) return null;
        var core = accessible(player, pos);
        if (core == null || core.settlementId() != quote.view.settlementId()
                || !core.state.instance.equals(quote.view.instance()) || !ColonyLink.owner(core.colony(), player)) return null;
        return core;
    }

    public static boolean confirm(ServerPlayer player, IBuilding target, BlockPos builder) {
        var quote = quotes.remove(player);
        var core = resolve(player, quote, target.getPosition());
        if (core == null || core.building != target || core.level() != quote.level
                || !quote.view.enabled() || quote.view.house() != null) return false;
        boolean instant = quote.view.action() == CoreView.Action.INSTANT;
        if (instant != GodMode.active(player)) return false;
        return Upgrades.confirm(core, quote.recipe, instant, builder);
    }

    static void cancelHouse(ServerPlayer player, AreaPackets.CancelHouse packet) {
        var quote = quotes.remove(player);
        var core = resolve(player, quote, packet.pos());
        if (core == null || !packet.instance().equals(core.state.instance) || quote.view.house() == null
                || quote.view.house().id() != packet.order() || core.state.house != packet.order()) return;
        HousePlacement.cancel(core);
    }

    static AreaPackets.Begin beginArea(ServerPlayer player, BlockPos pos) {
        var quote = quotes.remove(player);
        if (!(resolve(player, quote, pos) instanceof FacilityCore core)
                || core.state.area == null || !core.state.area.equals(quote.view.area())) return null;
        var max = core.maximum();
        var limit = core.limit();
        if (max == null || limit == null) return null;
        var snapshot = new AreaPackets.Snapshot(player.level().dimension().location(), pos,
                core.settlementId(), core.state.instance, core.state.area);
        return new AreaPackets.Begin(snapshot, max, limit, core.obstacles(limit));
    }

    static boolean applyArea(ServerPlayer player, AreaPackets.Apply packet) {
        var original = packet.original();
        if (!player.level().dimension().location().equals(original.dimension())
                || !original.core().closerToCenterThan(player.position(), 96)
                || !(ColonyLink.core(player.serverLevel(), original.core()) instanceof FacilityCore core)
                || !ColonyLink.owner(core.colony(), player) || !core.colony().getPermissions().hasPermission(player, Action.ACCESS_HUTS)
                || core.settlementId() != original.settlementId()
                || !core.state.instance.equals(original.instance()) || !original.area().equals(core.state.area)) return false;
        return core.selectArea(packet.requested());
    }
}
