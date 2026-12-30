package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.core.colony.buildings.modules.LivingBuildingModule;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import io.github.lvedy114.minecolonies.prosperity.config.ProsperityConfig;
import io.github.lvedy114.minecolonies.prosperity.core.CoreState;
import io.github.lvedy114.minecolonies.prosperity.housing.HousingRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LivingBuildingModule.class, remap = false)
abstract class LivingMixin {
    @Inject(method = "getModuleMax", at = @At("HEAD"), cancellable = true)
    private void prosperity$capacity(CallbackInfoReturnable<Integer> ci) {
        var home = ((LivingBuildingModule) (Object) this).getBuilding();
        if (CoreState.get(home) != null) {
            ci.setReturnValue(HousingRules.capacity(home));
        } else if (home != null && home.getBuildingType() == ModBuildings.home.get() && ColonyLink.type(home.getColony()) != null) {
            // During NBT load LIVING is restored before BED. Permit the configured maximum until both are ready.
            ci.setReturnValue(home.getBuildingLevel() > 0 ? ProsperityConfig.beds(home.getBuildingLevel()) : 0);
        }
    }
}
