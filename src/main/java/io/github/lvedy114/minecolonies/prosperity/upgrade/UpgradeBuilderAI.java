package io.github.lvedy114.minecolonies.prosperity.upgrade;

import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.colony.jobs.JobBuilder;
import com.minecolonies.core.entity.ai.workers.builder.EntityAIStructureBuilder;
import io.github.lvedy114.minecolonies.prosperity.core.AbstractCore;
import net.minecraft.world.InteractionHand;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.IDLE;

/** Adds a timed alternative to loading a structure. Real builder work orders always use the parent AI. */
public final class UpgradeBuilderAI extends EntityAIStructureBuilder {
    private enum State implements IAIState {
        UPGRADE;
        public boolean isOkayToEat() { return true; }
    }

    private int currentId;
    private long nextCheck;

    public UpgradeBuilderAI(JobBuilder job) {
        super(job);
        registerTarget(new AITarget<IAIState>(State.UPGRADE, this::work, 1));
    }

    @Override protected IAIState startWorkingAtOwnBuilding() {
        return building.getWorkOrder() instanceof UpgradeWork ? State.UPGRADE : super.startWorkingAtOwnBuilding();
    }

    @Override public IAIState loadRequirements() {
        return building.getWorkOrder() instanceof UpgradeWork ? State.UPGRADE : super.loadRequirements();
    }

    private IAIState work() {
        if (!(building.getWorkOrder() instanceof UpgradeWork order) || !world.isLoaded(building.getPosition())) return IDLE;
        if (!order.canBuild(building)) {
            order.setClaimedBy(null);
            building.setWorkOrder(null);
            return IDLE;
        }
        long now = world.getGameTime();
        if (order.getID() != currentId) {
            currentId = order.getID();
            nextCheck = now;
        }
        if (now < nextCheck) return State.UPGRADE;
        var target = order.getLocation();
        var core = AbstractCore.of(building.getColony().getServerBuildingManager().getBuilding(target));
        if (core == null || Upgrades.active(core) != order) return IDLE;
        var recipe = Upgrades.validate(core);
        if (recipe == null) return IDLE;
        if (core.tile() == null || core.townLevel() < recipe.minSettlement()) {
            nextCheck = now + 20;
            return State.UPGRADE;
        }
        var plan = BuilderSupplies.check(building, job.getCitizen(), recipe);
        var missing = plan.missing();
        order.demand(building, job.getCitizen(), missing, now);
        if (!missing.isEmpty()) {
            nextCheck = now + 20;
            return State.UPGRADE;
        }
        if (!walkToBuilding(core.building)) return State.UPGRADE;
        worker.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
        worker.swing(InteractionHand.MAIN_HAND);
        core.colony().markDirty();
        if (!order.advance(now, recipe) || !plan.pay(building)) return State.UPGRADE;
        building.complete(job.getCitizen());
        Upgrades.finish(core);
        return IDLE;
    }
}
