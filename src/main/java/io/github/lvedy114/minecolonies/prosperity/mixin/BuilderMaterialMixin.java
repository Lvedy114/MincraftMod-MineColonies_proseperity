package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.colony.workorders.IBuilderWorkOrder;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBuilder;
import com.minecolonies.core.entity.ai.workers.util.BuildingStructureHandler;
import io.github.lvedy114.minecolonies.prosperity.upgrade.BuilderSupplies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BuildingStructureHandler.class, remap = false)
abstract class BuilderMaterialMixin {
    @Shadow private IBuilderWorkOrder workOrder;

    @Unique private boolean prosperity$supplied() {
        return workOrder != null && workOrder.isClaimed() && workOrder.getColony() != null
                && workOrder.getColony().getServerBuildingManager().getBuilding(workOrder.getClaimedBy()) instanceof BuildingBuilder hut
                && hut.getWorkOrder() == workOrder && BuilderSupplies.creative(hut);
    }

    @Inject(method = "hasRequiredItems", at = @At("HEAD"), cancellable = true)
    private void prosperity$provide(CallbackInfoReturnable<Boolean> ci) {
        if (prosperity$supplied()) ci.setReturnValue(true);
    }

    @Inject(method = "consume", at = @At("HEAD"), cancellable = true)
    private void prosperity$consume(CallbackInfo ci) {
        if (prosperity$supplied()) ci.cancel();
    }
}
