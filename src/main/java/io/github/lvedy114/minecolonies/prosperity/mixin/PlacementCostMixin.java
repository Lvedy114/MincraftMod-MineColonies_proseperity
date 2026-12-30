package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HelperPlacement;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SurvivalHandler.class, remap = false)
abstract class PlacementCostMixin {
    // A standalone core has no construction site to fence off.
    @WrapWithCondition(method = "handle", at = @At(value = "INVOKE",
            target = "Lcom/minecolonies/core/entity/ai/workers/util/ConstructionTapeHelper;placeConstructionTape(Lnet/minecraft/util/Tuple;Lcom/minecolonies/api/colony/IColony;)V"))
    private boolean prosperity$showTape(Tuple<?, ?> corners, IColony colony) {
        return !((Object) this instanceof HelperPlacement);
    }

    // Both branches (first town and later placements) charge here after the native place event.
    @WrapOperation(method = "handle", at = @At(value = "INVOKE",
            target = "Lcom/minecolonies/api/util/InventoryUtils;reduceStackInItemHandler(Lnet/neoforged/neoforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;I)V"),
            require = 2)
    private void prosperity$afterPlacement(IItemHandler inventory, ItemStack stack, int count, Operation<Void> original) {
        if ((Object) this instanceof HelperPlacement helper && !helper.shouldCharge()) return;
        original.call(inventory, stack, count);
    }
}
