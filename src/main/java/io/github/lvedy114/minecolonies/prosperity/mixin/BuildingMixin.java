package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HousePlacement;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.core.CoreState;
import io.github.lvedy114.minecolonies.prosperity.network.CoreActions;
import io.github.lvedy114.minecolonies.prosperity.upgrade.Upgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractBuilding.class, remap = false)
abstract class BuildingMixin implements CoreState.Access {
    @Unique private CoreState prosperity$state;

    public CoreState prosperity$state() { return prosperity$state; }
    public void prosperity$attach(CoreState state) { prosperity$state = state; }

    @Inject(method = "pickUp", at = @At("HEAD"), cancellable = true)
    private void prosperity$pickup(Player player, CallbackInfo ci) {
        if (prosperity$state == null) return;
        var core = AbstractCore.of((IBuilding) this);
        if (core == null || !(player instanceof ServerPlayer server) || !ColonyLink.owner(core.colony(), server)
                || !server.canInteractWithBlock(core.position(), 4)
                || core.level() > 0 && !core.building.isDeconstructed()
                || core.state.upgrade != 0 || HousePlacement.active(core) != null) ci.cancel();
    }

    @Inject(method = "onDestroyed", at = @At("HEAD"))
    private void prosperity$cancelOrders(CallbackInfo ci) {
        if (prosperity$state == null) return;
        var core = AbstractCore.of((IBuilding) this);
        if (core == null) return;
        Upgrades.cancel(core);
        HousePlacement.cancel(core);
    }

    @Inject(method = "onPlacement", at = @At("HEAD"))
    private void prosperity$register(CallbackInfo ci) {
        ColonyLink.attach((IBuilding) this);
    }

    @Inject(method = "onUpgradeComplete", at = @At("HEAD"), cancellable = true)
    private void prosperity$completion(CallbackInfo ci) {
        if (prosperity$state != null && !prosperity$state.committing) ci.cancel();
    }

    @Inject(method = "calculateCorners", at = @At("HEAD"), cancellable = true)
    private void prosperity$bounds(CallbackInfo ci) {
        if (prosperity$state == null) return;
        var b = (IBuilding) this;
        var area = prosperity$state.area;
        if (area == null) b.setCorners(b.getPosition(), b.getPosition());
        else b.setCorners(area.min(), area.max());
        ci.cancel();
    }

    @Inject(method = "requestUpgrade", at = @At("HEAD"), cancellable = true)
    private void prosperity$upgrade(Player player, BlockPos builder, CallbackInfo ci) {
        if (prosperity$state == null) return;
        ci.cancel();
        if (player instanceof ServerPlayer server && !CoreActions.confirm(server, (IBuilding) this, builder))
            server.displayClientMessage(Component.translatable("prosperity.changed"), true);
    }

    @Inject(method = "serializeNBT(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
    private void prosperity$save(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> ci) {
        if (prosperity$state == null) return;
        ci.getReturnValue().put("Prosperity", prosperity$state.save());
    }

    @Inject(method = "deserializeNBT(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;)V", at = @At("RETURN"))
    private void prosperity$load(HolderLookup.Provider registries, CompoundTag tag, CallbackInfo ci) {
        if (tag.contains("Prosperity")) prosperity$state = new CoreState(tag.getCompound("Prosperity"));
    }
}
