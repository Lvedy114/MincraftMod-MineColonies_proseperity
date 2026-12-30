package io.github.lvedy114.minecolonies.prosperity.api.core;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public interface Core {
    ResourceLocation typeId();
    BlockPos position();
    int level();
    int settlementId();
}
