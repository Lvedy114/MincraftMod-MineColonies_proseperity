package io.github.lvedy114.minecolonies.prosperity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.network.AreaPackets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Local preview only. No blocks or server state change before explicit confirmation. */
@EventBusSubscriber(modid = MineColoniesProsperity.MOD_ID, value = Dist.CLIENT)
public final class AreaSelection {
    private static AreaSelection current;
    private final AreaPackets.Begin data;
    private final List<BlockPos> points = new ArrayList<>(2);
    private boolean held;

    private AreaSelection(AreaPackets.Begin data) { this.data = data; }

    public static void begin(AreaPackets.Begin packet) { current = new AreaSelection(packet); }

    static void reset() { current = null; }

    static void tick(Minecraft mc) {
        if (active() != null && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()) current.held = false;
    }

    static AreaSelection active() {
        if (current == null) return null;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()
                || !mc.level.dimension().location().equals(current.data.original().dimension())
                || !current.data.original().core().closerToCenterThan(mc.player.position(), 96)) {
            current = null;
        }
        return mc.screen == null ? current : null;
    }

    private BlockPos target() {
        if (points.size() == 2) return points.getLast();
        HitResult hit = Minecraft.getInstance().player.pick(72, 1, false);
        return hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : null;
    }

    private ManagedArea preview() { return preview(target()); }

    private ManagedArea preview(BlockPos aim) {
        if (aim == null) return null;
        return ManagedArea.between(points.isEmpty() ? aim : points.getFirst(), aim);
    }

    private String problem(ManagedArea box) {
        if (box == null) return "aim";
        if (!data.limit().contains(box)) return "outside";
        if (data.obstacles().stream().anyMatch(box::intersects)) return "overlap";
        if (!points.isEmpty() && !box.contains(data.original().core())) return "include";
        return "";
    }

    private void choose() {
        if (points.size() == 2) return;
        var pos = target();
        if (pos != null && data.limit().contains(pos)) points.add(pos);
    }

    private void undo() {
        if (!points.isEmpty()) points.removeLast();
    }

    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        if (active() == null || !(event.isAttack() || event.isUseItem())) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (current.held) return;
        current.held = true;
        if (event.isAttack()) current.undo();
        else current.choose();
    }

    @SubscribeEvent public static void key(InputEvent.Key event) {
        if (current == null || event.getAction() != GLFW.GLFW_PRESS) return;
        if (event.getKey() == GLFW.GLFW_KEY_ESCAPE) {
            current = null;
            return;
        }
        if (active() == null) return;
        if (event.getKey() == GLFW.GLFW_KEY_BACKSPACE) current.undo();
        if (event.getKey() == GLFW.GLFW_KEY_ENTER && current.points.size() == 2) {
            var box = current.preview();
            if (!current.problem(box).isEmpty()) return;
            PacketDistributor.sendToServer(new AreaPackets.Apply(current.data.original(), box));
            current = null;
        }
    }

    void drawSelection(PoseStack pose, MultiBufferSource buffers) {
        var aim = target();
        var box = preview(aim);
        AreaOverlay.drawCore(pose, buffers, data.original().core(), 0x62FFAF);
        AreaOverlay.drawBox(pose, buffers, data.maximum().box().inflate(0.018), 0x58B6FF, 0);
        if (!data.limit().equals(data.maximum())) AreaOverlay.drawBox(pose, buffers, data.limit().box().inflate(.014), 0x47EBC9, 0);
        AreaOverlay.drawBox(pose, buffers, data.original().area().box().inflate(0.01), 0xFFD373, 0);
        for (var obstacle : data.obstacles()) {
            AreaOverlay.drawBox(pose, buffers, obstacle.intersection(data.limit()).box(), 0xFF6856, 0.075f);
        }
        if (box != null) {
            int color = problem(box).isEmpty() ? 0x62FFAF : 0xFF4438;
            AreaOverlay.drawBox(pose, buffers, box.box().inflate(0.025), color, 0.16f);
            AreaOverlay.drawBox(pose, buffers, new AABB(aim).inflate(0.04), color, 0.28f);
        }
        for (var point : points) AreaOverlay.drawBox(pose, buffers, new AABB(point).inflate(0.055), 0xFFFAAF, 0.28f);
    }

    @SubscribeEvent public static void drawHud(RenderGuiEvent.Post event) {
        PlacementPreview.hud(event);
        if (active() == null) return;
        var g = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        var box = current.preview();
        String issue = current.problem(box);
        int color = issue.isEmpty() ? 0xFF79FBB8 : 0xFFFF8E77;
        int step = current.points.size();
        int x = g.guiWidth() / 2;
        g.fill(x - 148, 7, x + 148, 64, 0xE21D2427);
        g.fill(x - 148, 7, x + 148, 9, color);
        g.drawCenteredString(font, Component.translatable("prosperity.step" + step), x, 13, 0xFFFFDC94);
        String size = box == null ? "" : box.width() + " × " + box.depth() + " × " + box.height() + "   ";
        g.drawCenteredString(font, size + Component.translatable("prosperity." + (issue.isEmpty() ? "valid" : issue)).getString(), x, 26, color);
        g.drawCenteredString(font, Component.translatable("prosperity.legend"), x, 39, 0xFFC4DAE5);
        g.drawCenteredString(font, Component.translatable("prosperity.controls"), x, 51, 0xFFFFFFFF);
    }
}
