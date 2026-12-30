package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.core.network.messages.server.DirectPlaceMessage;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DirectPlaceMessage.class, remap = false)
abstract class DirectPlaceMixin {
    @Shadow @Final private BlockState state;
    @Shadow @Final private BlockPos pos;

    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void prosperity$check(IPayloadContext context, ServerPlayer player, CallbackInfo ci) {
        if (ColonyLink.hut(state.getBlock()) && (player.blockPosition().distSqr(pos) > 25
                || !ColonyLink.check(player, (AbstractBlockHut<?>) state.getBlock(), pos))) ci.cancel();
    }
}
