package io.github.lvedy114.minecolonies.prosperity.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HousePlacement;
import io.github.lvedy114.minecolonies.prosperity.network.AreaVisibility.Highlight;
import io.github.lvedy114.minecolonies.prosperity.network.AreaVisibility;
import io.github.lvedy114.minecolonies.prosperity.network.CoreView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** World overlays share one render pass. Only gap markers expire. */
@EventBusSubscriber(modid = MineColoniesProsperity.MOD_ID, value = Dist.CLIENT)
public final class AreaOverlay {
    private AreaOverlay() {}

    private static BlockPos gap;
    private static long gapExpiresAt;
    private static final long GAP_DURATION_MS = 30_000L;

    static void locateGap(BlockPos pos) {
        gap = pos;
        gapExpiresAt = Util.getMillis() + GAP_DURATION_MS;
        Minecraft.getInstance().player.displayClientMessage(
                Component.translatable("prosperity.room.gap", pos.toShortString()), true);
    }

    private static final Map<BlockPos, Highlight> highlights = new HashMap<>();
    private static ClientLevel visibleLevel;
    static boolean showing(BlockPos pos) {
        return visibleLevel == Minecraft.getInstance().level && highlights.containsKey(pos);
    }

    static boolean showing(CoreView view) {
        return showing(view.pos()) && highlights.get(view.pos()).instance().equals(view.instance());
    }

    static void toggle(CoreView view) {
        PacketDistributor.sendToServer(new AreaVisibility.SetVisible(view.pos(), view.instance(), !showing(view)));
    }

    public static void receive(ResourceLocation dimension, List<Highlight> entries) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(dimension)) return;
        visibleLevel = level;
        highlights.clear();
        for (var entry : entries) highlights.put(entry.pos(), entry);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (visibleLevel != mc.level || mc.player == null) {
            PlacementPreview.reset();
            highlights.clear();
            gap = null;
            AreaSelection.reset();
            visibleLevel = mc.level;
        }
        if (gap != null && Util.getMillis() >= gapExpiresAt) gap = null;
        SealOverlay.tick(mc);
        PlacementPreview.tick();
        AreaSelection.tick(mc);
    }

    @SubscribeEvent public static void drawWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        var selection = AreaSelection.active();
        boolean showing = !highlights.isEmpty() && visibleLevel == mc.level;
        boolean seals = SealOverlay.active(mc);
        var house = SettlementPicker.activeHouse();
        if (house == null && PlacementPreview.current() == null && selection == null && !showing && !seals && gap == null) return;

        var pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        try {
            pose.translate(-camera.x, -camera.y, -camera.z);
            if (seals) SealOverlay.draw(pose, buffers);
            if (PlacementPreview.current() != null || showing) {
                RenderSystem.enableDepthTest();
                PlacementPreview.drawModel(pose, buffers);
                MultiBufferSource depth = type -> buffers.getBuffer(
                        type == OVERLAY_FILL ? RenderType.debugFilledBox() : RenderType.lines());
                if (PlacementPreview.current() != null) PlacementPreview.drawRanges(pose, depth);
                if (showing) drawHighlights(pose, depth);
                buffers.endBatch(RenderType.debugFilledBox());
                buffers.endBatch(RenderType.lines());
            }
            RenderSystem.disableDepthTest();
            if (house != null) {
                var anchor = house.getPos();
                var footprint = HousePlacement.footprint(anchor, house.getBlueprint());
                drawBox(pose, buffers, footprint.box().inflate(.025), 0x58B6FF, 0);
                drawCore(pose, buffers, anchor, 0x62FFAF);
            }
            PlacementPreview.drawAnchor(pose, buffers);
            if (selection != null) selection.drawSelection(pose, buffers);
            if (showing) for (var pos : highlights.keySet()) drawAnchor(pose, buffers, pos, 0x62FFAF);
            buffers.endBatch(OVERLAY_FILL);
            buffers.endBatch(OVERLAY_LINES);
            if (gap != null && visibleLevel == mc.level && Util.getMillis() < gapExpiresAt) drawGap(pose, buffers);
        } finally {
            RenderSystem.enableDepthTest();
            pose.popPose();
        }
    }

    private static final RenderType OVERLAY_FILL = RenderType.create("prosperity_overlay_fill",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLE_STRIP, 1536,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).createCompositeState(false));
    private static final RenderType OVERLAY_LINES = RenderType.create("prosperity_overlay_lines",
            DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));

    private static void drawGap(PoseStack pose, MultiBufferSource.BufferSource buffers) {
        var box = new AABB(gap);
        LevelRenderer.addChainedFilledBoxVertices(pose, buffers.getBuffer(OVERLAY_FILL),
                box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, 1F, .12F, .08F, .34F);
        buffers.endBatch(OVERLAY_FILL);
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(OVERLAY_LINES), box, 1F, .12F, .08F, 1F);
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(OVERLAY_LINES), box.deflate(.18), 1F, .65F, .12F, 1F);
        buffers.endBatch(OVERLAY_LINES);
    }

    private static void drawHighlights(PoseStack pose, MultiBufferSource buffers) {
        for (var h : highlights.values()) {
            drawPin(pose, buffers, h.pos(), 0x62FFAF);
            drawBox(pose, buffers, h.maximum().box().inflate(.045), 0x58B6FF, 0);
            drawBox(pose, buffers, h.area().box().inflate(.015), 0x47EBC9, 0);
        }
    }

    static void drawAnchor(PoseStack pose, MultiBufferSource buffers, BlockPos core, int color) {
        drawBox(pose, buffers, new AABB(core).inflate(.022), color, .14f);
    }

    static void drawCore(PoseStack pose, MultiBufferSource buffers, BlockPos core, int color) {
        drawAnchor(pose, buffers, core, color);
        drawPin(pose, buffers, core, color);
    }

    static void drawPin(PoseStack pose, MultiBufferSource buffers, BlockPos core, int color) {
        // A raised pin remains visible when viewed across the top edge of a block.
        var center = Vec3.atBottomCenterOf(core).add(0, 1, 0);
        drawBox(pose, buffers, AABB.ofSize(center.add(0, .24, 0), .05, .48, .05), color, .65f);
        drawBox(pose, buffers, AABB.ofSize(center.add(0, .55, 0), .19, .19, .19), color, .85f);
    }

    static void drawBox(PoseStack pose, MultiBufferSource buffers, AABB box, int color, float alpha) {
        float r = (color >> 16 & 255) / 255F, g = (color >> 8 & 255) / 255F, b = (color & 255) / 255F;
        if (alpha > 0) LevelRenderer.addChainedFilledBoxVertices(pose, buffers.getBuffer(OVERLAY_FILL),
                box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, r, g, b, alpha);
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(OVERLAY_LINES), box, r, g, b, 1);
    }
}
