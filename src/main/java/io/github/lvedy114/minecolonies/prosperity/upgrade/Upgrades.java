package io.github.lvedy114.minecolonies.prosperity.upgrade;

import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBuilder;
import com.minecolonies.core.util.AdvancementUtils;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HousePlacement;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.core.FacilityCore;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeRecipes.Recipe;
import net.minecraft.core.BlockPos;

public final class Upgrades {
    private Upgrades() {}

    public static UpgradeWork active(AbstractCore core) {
        if (core.state.upgrade == 0) return null;
        var order = core.colony().getWorkManager().getWorkOrder(core.state.upgrade, UpgradeWork.class);
        return order != null && order.belongsTo(core) ? order : null;
    }

    public static boolean confirm(AbstractCore core, Recipe quoted, boolean instant, BlockPos builder) {
        if (HousePlacement.active(core) != null || core.level() >= core.building.getMaxBuildingLevel()
                || core.building.isPendingConstruction() || core.tile() == null) return false;
        if (instant) {
            cancel(core);
            finish(core);
            return true;
        }
        var recipe = UpgradeRecipes.next(core.typeId(), core.level());
        if (core.state.upgrade != 0 || recipe == null || !recipe.equals(quoted)
                || core.townLevel() < recipe.minSettlement()) return false;
        var order = new UpgradeWork(core, recipe, builder);
        if (order.isClaimed() && (!(core.colony().getServerBuildingManager().getBuilding(builder) instanceof BuildingBuilder hut)
                || !order.canBuild(hut))) return false;
        // The target is an existing, validated colony building. Skip the blueprint-only footprint check.
        core.colony().getWorkManager().addWorkOrder(order, true);
        if (order.getID() == 0) return false;
        core.state.upgrade = order.getID();
        AdvancementUtils.TriggerAdvancementPlayersForColony(core.colony(), player ->
                AdvancementTriggers.CREATE_BUILD_REQUEST.get().trigger(player, core.building.getBuildingType().getRegistryName().getPath(), order.getTargetLevel()));
        core.changed();
        return true;
    }

    public static void cancel(AbstractCore core) {
        if (core.state.upgrade == 0) return;
        var order = active(core);
        if (order != null) core.colony().getWorkManager().removeWorkOrder(order);
        core.state.upgrade = 0;
        core.changed();
    }

    public static Recipe validate(AbstractCore core) {
        var work = active(core);
        var recipe = UpgradeRecipes.next(core.typeId(), core.level());
        if (work != null && work.matches(recipe, core.level()) && core.level() < core.building.getMaxBuildingLevel())
            return recipe;
        cancel(core);
        return null;
    }

    static void finish(AbstractCore core) {
        int target = core.level() + 1;
        core.state.committing = true;
        try {
            core.building.setBuildingLevel(target);
            core.building.onUpgradeComplete(null, target);
        } finally {
            core.state.committing = false;
        }
        AdvancementUtils.TriggerAdvancementPlayersForColony(core.colony(), player ->
                AdvancementTriggers.COMPLETE_BUILD_REQUEST.get().trigger(player, core.building.getBuildingType().getRegistryName().getPath(), target));
        if (core instanceof FacilityCore facility) facility.reconcile();
        core.changed();
    }
}
