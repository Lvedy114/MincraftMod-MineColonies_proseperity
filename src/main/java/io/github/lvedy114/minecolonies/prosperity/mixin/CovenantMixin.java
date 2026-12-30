package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.network.messages.server.GetColonyInfoMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Allow another founding without changing ownership lookups elsewhere. */
@Mixin(value = {GetColonyInfoMessage.class, CreateColonyMessage.class}, remap = false)
abstract class CovenantMixin {
    @ModifyExpressionValue(method = "onExecute", at = @At(value = "INVOKE",
            target = "Lcom/minecolonies/api/colony/IColonyManager;getIColonyByOwner(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;)Lcom/minecolonies/api/colony/IColony;"))
    private IColony prosperity$multipleTowns(IColony owned) { return null; }
}
