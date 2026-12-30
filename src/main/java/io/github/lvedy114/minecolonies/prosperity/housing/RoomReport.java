package io.github.lvedy114.minecolonies.prosperity.housing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/** Derived from the live world. Only blocks inside this facility's management area are included. */
public record RoomReport(State state, List<Entry> entries, BlockPos gap) {
    public enum State { ENCLOSED, OPEN, BLOCKED, UNLOADED, TOO_LARGE }
    public enum Part { WALL, FLOOR, ROOF, INTERIOR }

    public record Entry(Part part, Block block, int count, Map<String, Integer> scores) {}

    static RoomReport empty(State state) {
        return new RoomReport(state, List.of(), null);
    }

    public Map<String, Integer> totals() {
        var result = new TreeMap<String, Integer>();
        for (var entry : entries) entry.scores.forEach((key, value) -> result.merge(key, value, Integer::sum));
        return result;
    }

    static final class Counter {
        private final Map<Part, Map<Block, Integer>> counts = new EnumMap<>(Part.class);

        void add(Part part, Block block) {
            counts.computeIfAbsent(part, ignored -> new HashMap<>()).merge(block, 1, Integer::sum);
        }

        RoomReport finish() {
            var lines = new ArrayList<Entry>();
            counts.forEach((part, blocks) -> blocks.forEach((block, count) -> {
                var scores = new TreeMap<String, Integer>();
                SpecialBlocks.bonuses(block, part).forEach((key, value) -> scores.put(key, value * count));
                lines.add(new Entry(part, block, count, Map.copyOf(scores)));
            }));
            lines.sort(Comparator.comparing(Entry::part).thenComparing(e -> BuiltInRegistries.BLOCK.getKey(e.block)));
            return new RoomReport(State.ENCLOSED, List.copyOf(lines), null);
        }
    }
}
