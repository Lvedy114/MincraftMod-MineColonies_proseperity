package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.core.event.EventHandler;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EventHandler.class, remap = false)
abstract class PlacementMixin {
    @Inject(method = "onBlockHutPlaced(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void prosperity$check(Level level, Player player, Block block, BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        if (player instanceof ServerPlayer server && ColonyLink.hut(block)
                && !ColonyLink.check(server, (AbstractBlockHut<?>) block, pos)) ci.setReturnValue(false);
    }
}
