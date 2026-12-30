package io.github.lvedy114.minecolonies.prosperity.housing;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.logging.LogUtils;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport.Part;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;

/** Exact block files take priority over tag defaults. Resolve tags at scan time after the reload completes. */
public final class SpecialBlocks extends SimpleJsonResourceReloadListener {
    private record Rules(Map<Part, Map<String, Integer>> values) {
        static Rules parse(JsonElement json) {
            var result = new EnumMap<Part, Map<String, Integer>>(Part.class);
            for (var section : json.getAsJsonObject().entrySet()) {
                // Existing housing data packs used "bonuses" for indoor furniture.
                var part = section.getKey().equals("bonuses") ? Part.INTERIOR
                        : Part.valueOf(section.getKey().toUpperCase(Locale.ROOT));
                var bonuses = new HashMap<String, Integer>();
                for (var entry : section.getValue().getAsJsonObject().entrySet()) {
                    String key = entry.getKey();
                    var value = entry.getValue().getAsJsonPrimitive();
                    if (!key.matches("[a-z0-9_]{1,48}") || !value.isNumber()) throw new JsonParseException(key);
                    int amount = value.getAsBigDecimal().intValueExact();
                    if (amount < -4096 || amount > 4096) throw new JsonParseException(key);
                    if (amount != 0) bonuses.put(key, amount);
                }
                if (result.put(part, Map.copyOf(bonuses)) != null) throw new JsonParseException("Duplicate " + part);
            }
            return new Rules(Map.copyOf(result));
        }
    }

    private record Tagged(TagKey<Block> tag, Rules rules) {}
    private record Table(Map<Block, Rules> blocks, List<Tagged> tags) {}
    private static volatile Table table = new Table(Map.of(), List.of());

    public SpecialBlocks() { super(new Gson(), "prosperity/housing_blocks"); }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        var blocks = new HashMap<Block, Rules>();
        var tags = new TreeMap<ResourceLocation, Tagged>();
        files.forEach((id, json) -> {
            try {
                var rules = Rules.parse(json);
                if (id.getPath().startsWith("tags/")) {
                    var tag = TagKey.create(Registries.BLOCK, id.withPath(id.getPath().substring("tags/".length())));
                    tags.put(id, new Tagged(tag, rules));
                } else {
                    blocks.put(BuiltInRegistries.BLOCK.getOptional(id).orElseThrow(), rules);
                }
            } catch (RuntimeException error) {
                LogUtils.getLogger().warn("Ignoring invalid room block {}: {}", id, error.toString());
            }
        });
        table = new Table(Map.copyOf(blocks), List.copyOf(tags.values()));
    }

    static Map<String, Integer> bonuses(Block block, Part part) {
        var current = table;
        var direct = current.blocks.get(block);
        if (direct != null) return direct.values.getOrDefault(part, Map.of());
        for (var tagged : current.tags) {
            if (block.defaultBlockState().is(tagged.tag) && tagged.rules.values.containsKey(part))
                return tagged.rules.values.get(part);
        }
        return Map.of();
    }
}
