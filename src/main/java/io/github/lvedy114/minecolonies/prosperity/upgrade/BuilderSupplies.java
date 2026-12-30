package io.github.lvedy114.minecolonies.prosperity.upgrade;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBuilder;
import com.minecolonies.core.tileentities.TileEntityColonyBuilding;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeRecipes.Material;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** A single server-thread inventory check. Never keep handlers across ticks or chunk unloads. */
public final class BuilderSupplies {
    private record Pull(IItemHandler source, int slot, ItemStack stack) {}
    private final List<Pull> pulls = new ArrayList<>();
    private final List<Material> missing = new ArrayList<>();

    public int missingCount(Material line) {
        for (var shortage : missing) if (shortage.item() == line.item()) return shortage.count();
        return 0;
    }

    List<Material> missing() { return List.copyOf(missing); }

    public static BuilderSupplies assigned(UpgradeWork order, UpgradeRecipes.Recipe recipe) {
        if (order == null || !order.isClaimed() || !(order.getColony().getServerBuildingManager()
                .getBuilding(order.getClaimedBy()) instanceof BuildingBuilder hut)) return null;
        var citizen = hut.getModule(WorkerBuildingModule.class).getFirstCitizen();
        return citizen == null ? null : check(hut, citizen, recipe);
    }

    public static boolean creative(BuildingBuilder hut) {
        var core = AbstractCore.of(hut);
        return core != null && core.tile() != null && scanSources(core, null);
    }

    /** Stop at the first creative chest. Only upgrade planning needs the other potential inventories. */
    private static boolean scanSources(AbstractCore core, List<BlockEntity> containers) {
        var area = core.state.area;
        if (area == null) return false;
        var cached = core.state.creativeSource;
        if (cached != null && area.contains(cached) && core.world.isLoaded(cached)
                && core.world.getBlockEntity(cached) instanceof CreativeBuilderChest.Source source && !source.isRemoved())
            return true;

        core.state.creativeSource = null;
        for (int x = area.min().getX() >> 4; x <= area.max().getX() >> 4; x++) {
            for (int z = area.min().getZ() >> 4; z <= area.max().getZ() >> 4; z++) {
                var chunk = core.world.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity.isRemoved() || !area.contains(entity.getBlockPos())) continue;
                    if (entity instanceof CreativeBuilderChest.Source) {
                        core.state.creativeSource = entity.getBlockPos().immutable();
                        return true;
                    }
                    if (containers != null && !(entity instanceof TileEntityColonyBuilding)) containers.add(entity);
                }
            }
        }
        return false;
    }

    /** Use the same building-level Stack requests as a native construction bucket. */
    static void requestMissing(BuildingBuilder hut, UpgradeRecipes.Recipe recipe, List<Material> missing) {
        var needed = new HashMap<Item, Integer>();
        for (var line : missing) needed.put(line.item(), line.count());
        for (var request : List.copyOf(hut.getOpenRequests(-1))) {
            if (!(request.getRequest() instanceof Stack stack)) continue;
            var item = stack.getStack().getItem();
            if (recipe.materials().stream().noneMatch(m -> m.item() == item)) continue;
            if (stack.getCount() == needed.getOrDefault(item, 0)) needed.remove(item);
            else hut.getColony().getRequestManager().updateRequestState(request.getId(), RequestState.CANCELLED);
        }
        needed.forEach((item, count) -> hut.createRequest(new Stack(item.getDefaultInstance(), count, 1), true));
    }

    /** A restored creative source must also release a worker already blocked on a Stack request. */
    public static void resumeBlueprint(BuildingBuilder hut) {
        if (!hut.hasWorkOrder() || hut.getWorkOrder() instanceof UpgradeWork || !creative(hut)) return;
        for (var citizen : hut.getAllAssignedCitizen()) {
            var pending = hut.getOpenRequestsOfCitizenOrBuilding(citizen.getId(), r ->
                    r.getRequest() instanceof Stack stack && (hut.hasResourceInBucket(stack.getStack())
                            || hut.getNeededResources().values().stream().anyMatch(res -> stack.matches(res.getItemStack()))));
            for (var request : pending)
                hut.getColony().getRequestManager().updateRequestState(request.getId(), RequestState.CANCELLED);
        }
    }

    static BuilderSupplies check(BuildingBuilder hut, ICitizenData citizen, UpgradeRecipes.Recipe recipe) {
        var plan = new BuilderSupplies();
        var core = AbstractCore.of(hut);
        var tile = core == null ? null : core.tile();
        if (tile == null || core.state.area == null) {
            plan.missing.addAll(recipe.materials());
            return plan;
        }
        var entities = new ArrayList<BlockEntity>();
        if (scanSources(core, entities)) return plan;
        var stock = new ArrayList<IItemHandler>();
        stock.add(citizen.getInventory());
        stock.add(tile.getInventory());
        for (var entity : entities) {
            // Inspect each chest half separately, even when its partner lies outside the area.
            var handler = entity instanceof ChestBlockEntity chest ? new InvWrapper(chest)
                    : core.world.getCapability(Capabilities.ItemHandler.BLOCK, entity.getBlockPos(), null);
            if (handler == null && entity instanceof Container container) handler = new InvWrapper(container);
            if (handler != null) stock.add(handler);
        }
        for (var line : recipe.materials()) plan.reserve(stock, line);
        return plan;
    }

    private void reserve(List<IItemHandler> stock, Material line) {
        int needed = line.count();
        for (var handler : stock) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                if (!handler.getStackInSlot(slot).is(line.item())) continue;
                var stack = handler.extractItem(slot, needed, true);
                if (stack.isEmpty() || !stack.is(line.item())) continue;
                pulls.add(new Pull(handler, slot, stack.copy()));
                needed -= stack.getCount();
                if (needed == 0) return;
            }
        }
        missing.add(new Material(line.item(), needed));
    }

    boolean pay(BuildingBuilder hut) {
        if (!missing.isEmpty()) return false;
        var taken = new ArrayList<Pull>();
        for (var pull : pulls) {
            var actual = pull.source.extractItem(pull.slot, pull.stack.getCount(), false);
            if (!actual.isEmpty()) taken.add(new Pull(pull.source, pull.slot, actual));
            if (ItemStack.matches(actual, pull.stack)) continue;
            // An external handler disagreed with simulation. Restore the partial withdrawal.
            for (var item : taken.reversed()) {
                var rest = ItemHandlerHelper.insertItemStacked(item.source, item.stack, false);
                if (!rest.isEmpty()) Block.popResource(hut.getColony().getWorld(), hut.getPosition(), rest);
            }
            return false;
        }
        return true;
    }
}
