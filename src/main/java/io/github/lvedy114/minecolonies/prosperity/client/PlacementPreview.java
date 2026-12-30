package io.github.lvedy114.minecolonies.prosperity.client;

import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.lvedy114.minecolonies.prosperity.core.BuildingWand;
import io.github.lvedy114.minecolonies.prosperity.network.CorePlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PlacementPreview {
    private static CorePlacement target;
    private static CorePlacement.Bounds bounds;
    private static int ticks;
    private static Direction baseFacing;

    private PlacementPreview() {}

    static CorePlacement current() { return target; }

    static void start(ResourceLocation town, ResourceLocation block) {
        var data = RenderingCache.getOrCreateBlueprintPreviewData(CoreTool.CACHE);
        if (baseFacing == null) baseFacing = Minecraft.getInstance().player.getDirection().getOpposite();
        request(new CorePlacement(town, block, data.getPos(), false, direction()));
    }

    private static void request(CorePlacement placement) {
        target = placement;
        bounds = null;
        ticks = 0;
        PacketDistributor.sendToServer(target);
    }

    static void clearTarget() { target = null; bounds = null; }

    static void reset() {
        clearTarget();
        baseFacing = null;
        RenderingCache.removeBlueprint(CoreTool.CACHE);
    }

    private static Direction direction() {
        var transform = RenderingCache.getOrCreateBlueprintPreviewData(CoreTool.CACHE).getRotationMirror();
        return transform.rotation().rotate(transform.mirror().mirror(baseFacing));
    }

    static void updatePosition() {
        if (target == null) return;
        var data = RenderingCache.getBlueprintPreviewData(CoreTool.CACHE);
        if (data == null || data.getPos() == null) { reset(); return; }
        var facing = direction();
        if (!target.pos().equals(data.getPos()) || target.facing() != facing) {
            request(new CorePlacement(target.town(), target.block(), data.getPos(), false, facing));
        }
    }

    public static void receive(CorePlacement.Bounds data) {
        if (data.request().equals(target)) bounds = data;
    }

    static void tick() {
        if (target == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || !BuildingWand.holding(mc.player)) {
            reset();
            return;
        }
        updatePosition();
        if (target != null && ++ticks % 20 == 0 && !mc.isPaused()) PacketDistributor.sendToServer(target);
    }

    static boolean ready() { return target != null && bounds != null && bounds.initial() != null; }

    static void confirm() {
        if (!ready()) return;
        PacketDistributor.sendToServer(new CorePlacement(target.town(), target.block(), target.pos(), true, target.facing()));
        reset();
    }

    static void drawModel(PoseStack pose, MultiBufferSource.BufferSource buffers) {
        if (target == null) return;
        var pos = target.pos();
        var model = BuildingWand.placementState(BuiltInRegistries.BLOCK.get(target.block()), target.facing());
        pose.pushPose();
        pose.translate(pos.getX(), pos.getY(), pos.getZ());
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(model, pose, buffers,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
        buffers.endBatch();
    }

    private static int anchorColor() {
        return bounds == null ? 0xFFE594 : ready() ? 0x62FFAF : 0xFF4438;
    }

    static void drawAnchor(PoseStack pose, MultiBufferSource buffers) {
        if (target != null) AreaOverlay.drawAnchor(pose, buffers, target.pos(), anchorColor());
    }

    static void drawRanges(PoseStack pose, MultiBufferSource buffers) {
        AreaOverlay.drawPin(pose, buffers, target.pos(), anchorColor());
        if (bounds == null) return;
        for (var neighbor : bounds.neighbors()) {
            AreaOverlay.drawBox(pose, buffers, neighbor.maximum().box().inflate(.085), 0xCE93FF, 0);
            AreaOverlay.drawBox(pose, buffers, neighbor.current().box().deflate(.065), 0x43E8D1, 0);
            AreaOverlay.drawCore(pose, buffers, neighbor.core(), 0x43E8D1);
        }
        if (ready()) {
            AreaOverlay.drawBox(pose, buffers, bounds.maximum().box().inflate(.045), 0x58B6FF, 0);
            AreaOverlay.drawBox(pose, buffers, bounds.initial().box().deflate(.025), 0xFFD373, 0);
        }
    }

    static void hud(RenderGuiEvent.Post e) {
        if (target == null) return;
        var g = e.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        int x = g.guiWidth() / 2;
        if (bounds != null && !bounds.neighbors().isEmpty()) {
            g.drawCenteredString(font, Component.translatable("prosperity.neighbors", bounds.neighbors().size()),
                    x, Minecraft.getInstance().screen == null ? 25 : 38, 0xFFFFFFFF);
        }
        if (Minecraft.getInstance().screen == null) {
            g.drawCenteredString(font, Component.translatable("prosperity.observe", target.pos().toShortString()), x, 12, 0xFFFFFFFF);
            return;
        }
        g.drawCenteredString(font, Component.translatable("prosperity.bounds", target.pos().toShortString()), x, 12, 0xFFFFDD90);
        g.drawCenteredString(font, Component.translatable("prosperity.move"), x, 25, 0xFFFFFFFF);
    }
}
