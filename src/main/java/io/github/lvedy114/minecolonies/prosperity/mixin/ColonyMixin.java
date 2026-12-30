package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.core.colony.Colony;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Colony.class, remap = false)
abstract class ColonyMixin implements ColonyLink.TypedColony {
    @Unique private ResourceLocation prosperity$type;

    public ResourceLocation prosperity$type() { return prosperity$type; }
    public void prosperity$found(ResourceLocation type) { prosperity$type = type; }

    @Inject(method = "read", at = @At("HEAD"))
    private void prosperity$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        prosperity$type = tag.contains("ProsperityType") ? ResourceLocation.tryParse(tag.getString("ProsperityType")) : null;
    }

    @Inject(method = "write", at = @At("HEAD"))
    private void prosperity$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> ci) {
        if (prosperity$type != null) tag.putString("ProsperityType", prosperity$type.toString());
    }

    @Inject(method = "updateChunkLoadTimer", at = @At("HEAD"), cancellable = true)
    private void prosperity$noTickets(CallbackInfo ci) {
        if (prosperity$type != null) ci.cancel();
    }
}
