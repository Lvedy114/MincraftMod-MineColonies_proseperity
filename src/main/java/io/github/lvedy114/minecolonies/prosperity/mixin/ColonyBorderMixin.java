package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.ldtteam.structurize.items.ModItems;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.minecolonies.core.client.render.worldevent.ColonyBorderRenderer;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.lvedy114.minecolonies.prosperity.core.BuildingWand;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ColonyBorderRenderer.class, remap = false)
abstract class ColonyBorderMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
    private static Item prosperity$tool(Item item) {
        return BuildingWand.holding(Minecraft.getInstance().player) ? ModItems.buildTool.get() : item;
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;bind()V"))
    private static void prosperity$visible(CallbackInfo ci) {
        if (BuildingWand.holding(Minecraft.getInstance().player)) RenderSystem.disableDepthTest();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;unbind()V"))
    private static void prosperity$restore(CallbackInfo ci) {
        if (BuildingWand.holding(Minecraft.getInstance().player)) RenderSystem.enableDepthTest();
    }
}
