package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.colony.buildings.AbstractSchematicProvider;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import io.github.lvedy114.minecolonies.prosperity.core.CoreState;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractSchematicProvider.class, remap = false)
abstract class SchematicMixin {
    @Inject(method = {"upgradeBuildingLevelToSchematicData", "safeUpdateTEDataFromSchematic"}, at = @At("HEAD"), cancellable = true)
    private void prosperity$skipSchematic(CallbackInfo ci) {
        var b = (IBuilding) this;
        if (CoreState.get(b) != null || ColonyLink.type(b.getColony()) != null
                && ColonyLink.hut(b.getBuildingType().getBuildingBlock())) ci.cancel();
    }

    @Inject(method = {"setBuildingLevel", "setDeconstructed"}, at = @At("HEAD"), cancellable = true)
    private void prosperity$level(CallbackInfo ci) {
        var state = CoreState.get((IBuilding) this);
        if (state != null && !state.committing) ci.cancel();
    }

    @Inject(method = "asyncPrestigeRecalc", at = @At("HEAD"), cancellable = true)
    private void prosperity$noBlueprintScore(CallbackInfo ci) {
        var building = (IBuilding) this;
        if (CoreState.get(building) != null) {
            building.getColony().getServerBuildingManager().clearPendingPrestigeCalc(building);
            ci.cancel();
        }
    }

    @Inject(method = "isInBuilding", at = @At("HEAD"), cancellable = true)
    private void prosperity$contains(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        var state = CoreState.get((IBuilding) this);
        if (state != null && state.area != null) ci.setReturnValue(state.area.contains(pos));
    }
}
