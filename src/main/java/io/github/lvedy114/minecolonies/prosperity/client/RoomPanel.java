package io.github.lvedy114.minecolonies.prosperity.client;

import io.github.lvedy114.minecolonies.prosperity.client.BuildControls.Line;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport.Part;
import io.github.lvedy114.minecolonies.prosperity.network.CoreView;
import io.github.lvedy114.minecolonies.prosperity.network.RoomView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** The native resource list doubles as a read-only room report. */
final class RoomPanel {
    enum Page { SUMMARY, STRUCTURE, INTERIOR }

    private final RoomView.Request request;
    private Page page = Page.SUMMARY;
    private RoomReport report;

    RoomPanel(CoreView view) {
        request = new RoomView.Request(view.pos(), view.instance());
    }

    void refresh() { PacketDistributor.sendToServer(request); }

    boolean update(RoomReport next) {
        if (next.equals(report)) return false;
        report = next;
        return true;
    }

    BlockPos gap() { return report == null ? null : report.gap(); }
    Page page() { return page; }

    void select(Page page) { this.page = page; }

    private static Component text(String key, Object... args) {
        return Component.translatable("prosperity.room." + key, args);
    }

    List<Line> lines() {
        if (report == null) return List.of(new Line(Items.CLOCK.getDefaultInstance(), text("loading")));
        if (report.state() != RoomReport.State.ENCLOSED) {
            var key = report.state().name().toLowerCase(Locale.ROOT);
            return List.of(new Line(Items.OAK_DOOR.getDefaultInstance(), text(key).copy().withStyle(ChatFormatting.YELLOW)),
                    new Line(Items.PAPER.getDefaultInstance(), text("no_scores")));
        }
        var lines = new ArrayList<Line>();
        switch (page) {
            case SUMMARY -> summary(lines);
            case STRUCTURE -> {
                details(lines, Part.WALL, Items.BRICKS);
                details(lines, Part.FLOOR, Items.OAK_PLANKS);
                details(lines, Part.ROOF, Items.BRICK_STAIRS);
            }
            case INTERIOR -> details(lines, Part.INTERIOR, Items.CHEST);
        }
        return lines;
    }

    private int count(Part part) {
        return report.entries().stream().filter(row -> row.part() == part).mapToInt(RoomReport.Entry::count).sum();
    }

    private void summary(List<Line> lines) {
        lines.add(new Line(Items.OAK_DOOR.getDefaultInstance(), text("enclosed").copy().withStyle(ChatFormatting.GREEN)));
        lines.add(new Line(Items.BRICKS.getDefaultInstance(),
                text("shell", count(Part.WALL), count(Part.FLOOR), count(Part.ROOF))));
        lines.add(new Line(Items.CHEST.getDefaultInstance(), text("interior", count(Part.INTERIOR))));
        var totals = report.totals();
        if (totals.isEmpty()) lines.add(new Line(Items.PAPER.getDefaultInstance(), text("empty")));
        totals.forEach((key, value) -> lines.add(new Line(ItemStack.EMPTY, score(key, value))));
    }

    private void details(List<Line> lines, Part part, Item icon) {
        var title = text(part.name().toLowerCase(Locale.ROOT), count(part));
        lines.add(new Line(icon.getDefaultInstance(), title.copy().withStyle(ChatFormatting.GOLD)));
        for (var row : report.entries()) {
            if (row.part() != part) continue;
            var stack = row.block().asItem().getDefaultInstance();
            var name = row.block().getName().copy().append(" × " + row.count());
            // The native resourceName field is 225 pixels wide.
            for (var entry : new TreeMap<>(row.scores()).entrySet()) {
                var bonus = score(entry.getKey(), entry.getValue());
                var combined = name.copy().append("     ").append(bonus);
                if (Minecraft.getInstance().font.width(combined) <= 225) {
                    name = combined;
                } else {
                    lines.add(new Line(stack, name));
                    stack = ItemStack.EMPTY;
                    name = bonus.copy();
                }
            }
            lines.add(new Line(stack, name));
        }
    }

    private static Component score(String key, int value) {
        var name = Component.translatableWithFallback("prosperity.bonus." + key, key);
        var amount = Component.literal(value > 0 ? "+" + value : Integer.toString(value))
                .withStyle(value >= 0 ? ChatFormatting.AQUA : ChatFormatting.RED);
        return name.append("  ").append(amount);
    }
}
