package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.gui.WindowBuildBuilding;
import io.github.lvedy114.minecolonies.prosperity.client.BuildControls;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WindowBuildBuilding.class, remap = false)
abstract class BuildWindowMixin implements BuildControls.Host {
    @Shadow @Final private IBuildingView building;
    @Shadow @Final private List<Tuple<String, BlockPos>> builders;
    @Shadow private void updateBuilders() { throw new AssertionError(); }
    @Unique private BuildControls prosperity$controls;

    public BuildControls prosperity$controls() { return prosperity$controls; }

    @Inject(method = "onOpened", at = @At("HEAD"), cancellable = true)
    private void prosperity$open(CallbackInfo ci) {
        if (!ColonyLink.hut(building.getBuildingType().getBuildingBlock())) return;
        updateBuilders();
        prosperity$controls = new BuildControls((WindowBuildBuilding) (Object) this, building, builders);
        ci.cancel();
    }

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void prosperity$refresh(CallbackInfo ci) {
        if (prosperity$controls != null) prosperity$controls.tick();
    }
}
