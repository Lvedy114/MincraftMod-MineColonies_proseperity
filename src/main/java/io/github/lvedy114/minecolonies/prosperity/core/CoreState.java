package io.github.lvedy114.minecolonies.prosperity.core;

import com.minecolonies.api.colony.buildings.IBuilding;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** Only Prosperity-specific settings and work. The native building owns level, inventory and assignments. */
public final class CoreState {
    public interface Access {
        CoreState prosperity$state();
        void prosperity$attach(CoreState state);
    }

    public static CoreState get(IBuilding building) {
        return building instanceof Access a ? a.prosperity$state() : null;
    }

    public final UUID instance;
    public final ResourceLocation type, category;
    public int upgrade;
    public transient boolean committing;
    public int house;
    public boolean manual;
    public ManagedArea area;
    // Only a lookup hint. Revalidate against the current area and loaded block entity before every use.
    public transient BlockPos creativeSource;
    // Derived room data is never saved or used to resurrect scores from unloaded chunks.
    public transient RoomReport report;
    public transient long roomScanTick;

    public CoreState(ResourceLocation type, ResourceLocation category) {
        this.type = type;
        this.category = category;
        instance = UUID.randomUUID();
    }

    public CoreState(CompoundTag tag) {
        type = ResourceLocation.parse(tag.getString("Type"));
        instance = tag.getUUID("Instance");
        category = tag.contains("Category") ? ResourceLocation.parse(tag.getString("Category")) : null;
        if (tag.contains("Min")) area = ManagedArea.between(BlockPos.of(tag.getLong("Min")), BlockPos.of(tag.getLong("Max")));
        manual = tag.getBoolean("Manual");
        house = tag.getInt("HouseOrder");
        upgrade = tag.getInt("UpgradeOrder");
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Type", type.toString());
        tag.putUUID("Instance", instance);
        if (category != null) tag.putString("Category", category.toString());
        if (area != null) {
            tag.putLong("Min", area.min().asLong());
            tag.putLong("Max", area.max().asLong());
        }
        tag.putBoolean("Manual", manual);
        tag.putInt("HouseOrder", house);
        tag.putInt("UpgradeOrder", upgrade);
        return tag;
    }
}
