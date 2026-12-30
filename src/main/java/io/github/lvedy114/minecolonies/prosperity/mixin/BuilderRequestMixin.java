package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.core.colony.buildings.modules.BuildingResourcesModule;
import com.minecolonies.core.colony.buildings.utils.BuilderBucket;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBuilder;
import io.github.lvedy114.minecolonies.prosperity.upgrade.BuilderSupplies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BuildingResourcesModule.class, remap = false)
abstract class BuilderRequestMixin {
    @Inject(method = "checkOrRequestBucket", at = @At("HEAD"), cancellable = true)
    private void prosperity$localSupply(BuilderBucket bucket, ICitizenData worker, CallbackInfo ci) {
        if (worker != null && worker.getWorkBuilding() instanceof BuildingBuilder hut
                && hut.hasWorkOrder() && BuilderSupplies.creative(hut)) ci.cancel();
    }
}
