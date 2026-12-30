package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.tileentities.TileEntityColonyBuilding;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyFounding;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CreateColonyMessage.class, remap = false)
abstract class FoundingMixin {
    @Shadow @Final private BlockPos townHall;

    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void prosperity$validate(IPayloadContext ctx, ServerPlayer sender, CallbackInfo ci) {
        if (!ColonyFounding.canSign(sender, townHall)) ci.cancel();
    }

    @ModifyExpressionValue(method = "onExecute", at = @At(value = "INVOKE",
            target = "Lcom/minecolonies/api/colony/IColonyManager;createColony(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Ljava/lang/String;Ljava/lang/String;)Lcom/minecolonies/api/colony/IColony;"))
    private IColony prosperity$tagBeforeRegistration(IColony colony) {
        if (colony instanceof ColonyLink.TypedColony typed
                && colony.getWorld().getBlockEntity(townHall) instanceof TileEntityColonyBuilding tile) {
            typed.prosperity$found(ColonyFounding.hallType(tile));
            colony.markDirty();
        }
        return colony;
    }
}
