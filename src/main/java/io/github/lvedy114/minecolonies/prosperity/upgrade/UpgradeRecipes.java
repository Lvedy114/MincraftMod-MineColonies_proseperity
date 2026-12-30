package io.github.lvedy114.minecolonies.prosperity.upgrade;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.config.ProsperityConfig;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public final class UpgradeRecipes extends SimpleJsonResourceReloadListener {
    public record Material(Item item, int count) {}

    public record Recipe(int minSettlement, int workTicks, List<Material> materials) {
        public String signature() {
            var key = new StringBuilder(minSettlement + ":" + workTicks);
            for (var m : materials) key.append('/').append(BuiltInRegistries.ITEM.getKey(m.item())).append('=').append(m.count());
            return key.toString();
        }
    }

    private record Rules(Map<ResourceLocation, Recipe> recipes, List<ManagedArea> builderOffsets) {}
    private static volatile Rules rules = new Rules(Map.of(), List.of());
    public UpgradeRecipes() { super(new Gson(), "core_upgrades"); }

    public static Recipe next(ResourceLocation type, int level) {
        return rules.recipes.get(type.withSuffix("/" + (level + 1)));
    }

    public static ManagedArea builderArea(BlockPos core, int level) {
        var table = rules.builderOffsets;
        if (table.isEmpty()) return ManagedArea.between(core, core);
        var bounds = table.get(Math.clamp(level, 1, table.size()) - 1);
        return ManagedArea.between(core.offset(bounds.min()), core.offset(bounds.max()));
    }

    // Older cost-only overrides inherit the range from the next lower pack.
    private static JsonElement range(ResourceLocation id, JsonElement file, ResourceManager resources) throws IOException {
        if (file != null && file.getAsJsonObject().has("management_range"))
            return file.getAsJsonObject().get("management_range");
        for (var resource : resources.getResourceStack(id.withPath("core_upgrades/" + id.getPath() + ".json")).reversed()) {
            try (var reader = resource.openAsReader()) {
                var value = JsonParser.parseReader(reader).getAsJsonObject().get("management_range");
                if (value != null) return value;
            }
        }
        throw new JsonParseException("Missing management_range in " + id);
    }

    private static List<ManagedArea> builderOffsets(Map<ResourceLocation, JsonElement> files, ResourceManager resources) throws IOException {
        var offsets = new ArrayList<ManagedArea>();
        for (int i = 1; i <= ProsperityConfig.MAX_LEVEL; i++) {
            var id = MineColoniesProsperity.id("builder/" + i);
            var axes = range(id, files.get(id), resources).getAsJsonArray();
            if (axes.size() != 3) throw new JsonParseException("Expected [X, Y, Z] at " + id);
            int x = positive(axes.get(0)), y = positive(axes.get(1)), z = positive(axes.get(2));
            if (x > 65 || y > 65 || z > 65) throw new JsonParseException("Side exceeds 65 at " + id);
            var min = new BlockPos((1 - x) / 2, (1 - y) / 2, (1 - z) / 2);
            var box = new ManagedArea(min, new BlockPos(x / 2, y / 2, z / 2));
            if (!offsets.isEmpty() && !box.contains(offsets.getLast())) throw new JsonParseException("Range shrinks at " + id);
            offsets.add(box);
        }
        return List.copyOf(offsets);
    }

    private static int positive(JsonElement value) {
        int n = value.getAsBigDecimal().intValueExact();
        if (n < 1 || n > 1_000_000) throw new JsonParseException("Quantity outside allowed range");
        return n;
    }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        var result = new HashMap<ResourceLocation, Recipe>();
        for (var file : files.entrySet()) {
            var id = file.getKey();
            var json = file.getValue();
            try {
                if (!id.getPath().matches(".+/[1-9][0-9]*")) throw new JsonParseException("Expected type/target_level");
                var obj = json.getAsJsonObject();
                var materials = new ArrayList<Material>();
                var seen = new HashSet<Item>();
                for (var entry : obj.getAsJsonObject("items").entrySet()) {
                    var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(entry.getKey())).orElseThrow();
                    int count = positive(entry.getValue());
                    if (item == Items.AIR || !seen.add(item)) throw new JsonParseException("Air or duplicate material");
                    materials.add(new Material(item, count));
                }
                if (materials.isEmpty()) throw new JsonParseException("Empty materials");
                int minimum = obj.has("min_settlement_level") ? obj.get("min_settlement_level").getAsBigDecimal().intValueExact() : 0;
                if (minimum < 0) throw new JsonParseException("Negative settlement requirement");
                materials.sort(Comparator.comparing(m -> BuiltInRegistries.ITEM.getKey(m.item())));
                result.put(id, new Recipe(minimum, positive(obj.get("work_ticks")), List.copyOf(materials)));
            } catch (RuntimeException e) {
                LogUtils.getLogger().error("Invalid upgrade {}, retaining previous rules", id, e);
                return;
            }
        }
        try {
            rules = new Rules(Map.copyOf(result), builderOffsets(files, resources));
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("Invalid builder management range, retaining previous upgrade rules", e);
        }
    }
}
