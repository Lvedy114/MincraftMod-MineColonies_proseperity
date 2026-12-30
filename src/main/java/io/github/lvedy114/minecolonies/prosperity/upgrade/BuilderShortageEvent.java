package io.github.lvedy114.minecolonies.prosperity.upgrade;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBuilder;
import java.util.List;
import net.neoforged.bus.api.Event;

/** Warehouse extension point. Replace the order's outstanding demand. An empty list withdraws it. */
public final class BuilderShortageEvent extends Event {
    public final UpgradeWork order;
    public final BuildingBuilder hut;
    public final ICitizenData worker;
    public final List<UpgradeRecipes.Material> missing;

    BuilderShortageEvent(UpgradeWork order, BuildingBuilder hut, ICitizenData worker, List<UpgradeRecipes.Material> missing) {
        this.order = order;
        this.hut = hut;
        this.worker = worker;
        this.missing = List.copyOf(missing);
    }
}
