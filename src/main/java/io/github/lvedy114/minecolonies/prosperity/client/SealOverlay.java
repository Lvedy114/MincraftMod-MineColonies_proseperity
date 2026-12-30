package io.github.lvedy114.minecolonies.prosperity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.lvedy114.minecolonies.prosperity.core.BuildingWand;
import io.github.lvedy114.minecolonies.prosperity.core.RoomSeal;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

/** Only visit loaded chunk palettes while a wand is held. No block entities or server packets. */
final class SealOverlay {
    private static final List<BlockPos> positions = new ArrayList<>();
    private static ClientLevel level;
    private static int delay;

    private SealOverlay() {}

    static void tick(Minecraft mc) {
        if (mc.level == null || !BuildingWand.holding(mc.player)) {
            level = null;
            positions.clear();
            return;
        }
        if (level == mc.level && --delay > 0) return;
        level = mc.level;
        delay = 5;
        positions.clear();
        var center = mc.player.chunkPosition();
        for (int x = center.x - 2; x <= center.x + 2; x++) {
            for (int z = center.z - 2; z <= center.z + 2; z++) {
                var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null) chunk.findBlocks(state -> state.getBlock() instanceof RoomSeal, (pos, state) -> {
                    if (pos.closerToCenterThan(mc.player.position(), 32)) positions.add(pos.immutable());
                });
            }
        }
    }

    static boolean active(Minecraft mc) {
        return level == mc.level && !positions.isEmpty() && BuildingWand.holding(mc.player);
    }

    static void draw(PoseStack pose, MultiBufferSource buffers) {
        for (var pos : positions) {
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof RoomSeal)
                AreaOverlay.drawBox(pose, buffers, new AABB(pos).deflate(0.035), 0x4EDFF5, 0.16F);
        }
    }
}
