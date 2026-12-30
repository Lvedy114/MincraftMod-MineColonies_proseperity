package io.github.lvedy114.minecolonies.prosperity.core;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.interfaces.IRSComponentBlock;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.buildings.registry.IBuildingRegistry;
import com.mojang.logging.LogUtils;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** A town's allowed facilities and their native implementations. No implicit common facilities. */
public final class SettlementTypes extends SimpleJsonResourceReloadListener {
    public record Facility(ResourceLocation id, ResourceLocation category, AbstractBlockHut<?> block) {}
    public record Town(ResourceLocation id, List<Facility> facilities) {
        public Facility find(AbstractBlockHut<?> hut) {
            for (var f : facilities) if (f.block.getBuildingEntry() == hut.getBuildingEntry()) return f;
            return null;
        }
    }
    public static final ResourceLocation DEFAULT = MineColoniesProsperity.id("settlement");
    private static volatile Map<ResourceLocation, Town> towns = Map.of();
    public SettlementTypes() { super(new Gson(), "prosperity/settlements"); }

    public static Town town(ResourceLocation id) { return id == null ? null : towns.get(id); }

    public static Collection<Town> all() { return towns.values(); }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        var result = new TreeMap<ResourceLocation, Town>();
        var catalog = new HashMap<ResourceLocation, AbstractBlockHut<?>>();
        var registry = IBuildingRegistry.getInstance();
        for (var file : files.entrySet()) {
            try {
                var list = new ArrayList<Facility>();
                var ids = new HashSet<ResourceLocation>();
                var seen = new HashSet<AbstractBlockHut<?>>();
                for (var element : file.getValue().getAsJsonObject().getAsJsonArray("facilities")) {
                    var obj = element.getAsJsonObject();
                    var id = ResourceLocation.parse(obj.get("id").getAsString());
                    var category = ResourceLocation.parse(obj.get("category").getAsString());
                    var nativeId = ResourceLocation.parse(obj.get("building").getAsString());
                    var entry = registry.getOptional(nativeId).orElseThrow();
                    if (!ids.add(id) || files.containsKey(id) || entry == ModBuildings.townHall.get()
                            || !(entry.getBuildingBlock() instanceof AbstractBlockHut<?> hut)
                            || hut instanceof IRSComponentBlock || !seen.add(hut))
                        throw new JsonParseException("Ambiguous or invalid building " + nativeId);
                    var facility = new Facility(id, category, hut);
                    if (catalog.computeIfAbsent(id, key -> hut) != hut)
                        throw new JsonParseException("Inconsistent facility " + id);
                    list.add(facility);
                }
                result.put(file.getKey(), new Town(file.getKey(), List.copyOf(list)));
            } catch (RuntimeException ex) {
                LogUtils.getLogger().error("Invalid settlement {}, retaining previous rules", file.getKey(), ex);
                return;
            }
        }
        towns = Collections.unmodifiableMap(result);
    }
}
