package io.github.lvedy114.minecolonies.prosperity.upgrade;

import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Virtual material source. Only builder work can draw from it, never players or automation. */
public final class CreativeBuilderChest extends Block implements EntityBlock {
    public CreativeBuilderChest() { super(Properties.ofFullCopy(Blocks.BARREL)); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Source(pos, state);
    }

    // Indexed by the loaded chunk, without a ticker or a public item capability.
    public static final class Source extends BlockEntity {
        public Source(BlockPos pos, BlockState state) {
            super(MineColoniesProsperity.CHEST_ENTITY.get(), pos, state);
        }
    }
}
