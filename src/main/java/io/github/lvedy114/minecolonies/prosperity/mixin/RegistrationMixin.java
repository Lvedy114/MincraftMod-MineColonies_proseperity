package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.managers.RegisteredStructureManager;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RegisteredStructureManager.class, remap = false)
abstract class RegistrationMixin {
    @Shadow @Final private Colony colony;

    @Inject(method = "canPlaceAt", at = @At("HEAD"), cancellable = true)
    private void prosperity$tool(Block block, BlockPos pos, Player player, CallbackInfoReturnable<Boolean> ci) {
        if (ColonyLink.type(colony) != null && ColonyLink.hut(block)
                && !ColonyLink.allowed(colony, (AbstractBlockHut<?>) block, pos)) ci.setReturnValue(false);
    }

    @Inject(method = "addNewBuilding", at = @At("HEAD"), cancellable = true)
    private void prosperity$validate(AbstractTileEntityColonyBuilding tile, Level level, CallbackInfoReturnable<IBuilding> ci) {
        var block = tile.getBlockState().getBlock();
        if (ColonyLink.type(colony) == null || !ColonyLink.hut(block)) return;
        var hut = (AbstractBlockHut<?>) block;
        if (!hut.getBuildingEntry().getRegistryName().equals(tile.getBuildingName())
                || !ColonyLink.allowed(colony, hut, tile.getBlockPos())) ci.setReturnValue(null);
    }
}
