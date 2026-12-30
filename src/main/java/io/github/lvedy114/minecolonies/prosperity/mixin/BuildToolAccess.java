package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.ldtteam.structurize.client.gui.WindowExtendedBuildTool;
import com.ldtteam.structurize.network.messages.BuildToolPlacementMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = WindowExtendedBuildTool.class, remap = false)
public interface BuildToolAccess {
    @Invoker("handlePlacement")
    void prosperity$place(BuildToolPlacementMessage.HandlerType mode, String handlerId);
}
