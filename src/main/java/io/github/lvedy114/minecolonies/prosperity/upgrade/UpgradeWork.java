package io.github.lvedy114.minecolonies.prosperity.upgrade;

import com.ldtteam.structurize.api.RotationMirror;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHallView;
import com.minecolonies.api.colony.workorders.IWorkManager;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBuilder;
import com.minecolonies.core.colony.workorders.AbstractWorkOrder;
import com.minecolonies.core.colony.workorders.view.AbstractWorkOrderView;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import io.github.lvedy114.minecolonies.prosperity.core.CoreState;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;

/** MineColonies owns dispatch, priority, cancellation and persistence. The footprint is one existing core. */
public final class UpgradeWork extends AbstractWorkOrder {
    private record Demand(BuildingBuilder hut, ICitizenData worker, List<UpgradeRecipes.Material> missing) {}
    private Demand demand;
    private long nextRequest;
    private UUID instance;
    private String quote;
    private int ticks;
    private UpgradeRecipes.Recipe verified;
    private long lastWorkTick = Long.MIN_VALUE;

    public UpgradeWork() {} // Native NBT factory

    UpgradeWork(AbstractCore core, UpgradeRecipes.Recipe recipe, BlockPos builder) {
        super(MineColoniesProsperity.MOD_ID, core.typeId().getPath() + (core.level() + 1),
                core.typeId().toLanguageKey("core"), core.level() == 0 ? WorkOrderType.BUILD : WorkOrderType.UPGRADE,
                core.position(), RotationMirror.NONE, core.level(), core.level() + 1);
        box = new AABB(core.position());
        instance = core.state.instance;
        quote = recipe.signature();
        verified = recipe;
        setClaimedBy(builder);
    }

    public int ticks() { return ticks; }

    @Override public boolean canBuild(IBuilding hut) {
        return canBuildIgnoringDistance(hut, hut.getPosition(), hut.getBuildingLevel());
    }

    @Override public boolean canBuildIgnoringDistance(IBuilding hut, BlockPos pos, int level) {
        return hut instanceof BuildingBuilder && (level > 0 || pos.equals(getLocation()));
    }

    boolean belongsTo(AbstractCore core) {
        return getLocation().equals(core.position()) && core.state.instance.equals(instance);
    }

    @Override public boolean isValid(IColony colony) {
        var building = colony.getServerBuildingManager().getBuilding(getLocation());
        var state = CoreState.get(building);
        return state != null && state.instance.equals(instance) && state.upgrade == getID()
                && building.getBuildingLevel() == getCurrentLevel();
    }

    /** Reconcile native requests on changes and retry outstanding shortages every five seconds. */
    void demand(BuildingBuilder hut, ICitizenData worker, List<UpgradeRecipes.Material> missing, long now) {
        boolean changed = demand == null || demand.hut != hut || demand.worker != worker || !demand.missing.equals(missing);
        if (!changed && (missing.isEmpty() || now < nextRequest)) return;
        BuilderSupplies.requestMissing(hut, verified, missing);
        nextRequest = now + 100;
        if (!changed) return;
        boolean wasMissing = demand != null && !demand.missing.isEmpty();
        demand = new Demand(hut, worker, missing);
        if (wasMissing || !missing.isEmpty())
            NeoForge.EVENT_BUS.post(new BuilderShortageEvent(this, hut, worker, missing));
    }

    @Override public void onRemoved(IColony colony) {
        if (demand != null && !demand.missing.isEmpty()) {
            NeoForge.EVENT_BUS.post(new BuilderShortageEvent(this, demand.hut, demand.worker, List.of()));
        }
        demand = null;
        var core = AbstractCore.of(colony.getServerBuildingManager().getBuilding(getLocation()));
        if (core != null && belongsTo(core) && core.state.upgrade == getID()) {
            core.state.upgrade = 0;
            core.changed();
        }
    }

    public boolean matches(UpgradeRecipes.Recipe recipe, int level) {
        if (getCurrentLevel() != level || recipe == null) return false;
        if (verified == recipe) return true;
        if (!quote.equals(recipe.signature())) return false;
        verified = recipe;
        return true;
    }

    public boolean advance(long now, UpgradeRecipes.Recipe recipe) {
        if (lastWorkTick == now) return false;
        lastWorkTick = now;
        ticks = Math.min(recipe.workTicks(), ticks + AbstractEntityCitizen.ENTITY_AI_TICKRATE);
        return ticks == recipe.workTicks();
    }

    @Override public void write(CompoundTag tag) {
        super.write(tag);
        tag.putUUID("CoreInstance", instance);
        tag.putString("Quote", quote);
        tag.putInt("WorkTicks", ticks);
    }

    @Override public void read(CompoundTag tag, IWorkManager manager) {
        super.read(tag, manager);
        instance = tag.getUUID("CoreInstance");
        quote = tag.getString("Quote");
        ticks = tag.getInt("WorkTicks");
    }

    public static final class View extends AbstractWorkOrderView {
        @Override public Component getDisplayName() {
            return Component.translatable(getTranslationKey()).append(" → " + getTargetLevel());
        }

        @Override public boolean shouldShowIn(IBuildingView view) {
            return view instanceof ITownHallView || view instanceof BuildingBuilder.View;
        }

        @Override public boolean canBuildIgnoringDistance(BlockPos pos, int level) {
            return level > 0 || pos.equals(getLocation());
        }
    }
}
