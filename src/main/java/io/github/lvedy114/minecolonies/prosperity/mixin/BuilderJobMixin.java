package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.core.colony.jobs.JobBuilder;
import com.minecolonies.core.entity.ai.workers.builder.EntityAIStructureBuilder;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeBuilderAI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = JobBuilder.class, remap = false)
abstract class BuilderJobMixin {
    @Inject(method = "generateAI()Lcom/minecolonies/core/entity/ai/workers/builder/EntityAIStructureBuilder;",
            at = @At("HEAD"), cancellable = true)
    private void prosperity$worker(CallbackInfoReturnable<EntityAIStructureBuilder> ci) {
        var job = (JobBuilder) (Object) this;
        if (ColonyLink.type(job.getColony()) != null) ci.setReturnValue(new UpgradeBuilderAI(job));
    }
}
