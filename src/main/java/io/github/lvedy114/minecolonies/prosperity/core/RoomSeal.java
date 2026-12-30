package io.github.lvedy114.minecolonies.prosperity.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.StructureVoidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class RoomSeal extends StructureVoidBlock {
    public RoomSeal() {
        super(Properties.of().noCollission().noOcclusion().replaceable().strength(0.4F).noTerrainParticles());
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player && BuildingWand.holding(player)
                ? Shapes.block() : Shapes.empty();
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return BuildingWand.holding(context.getPlayer()) ? defaultBlockState() : null;
    }

    @Override protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return !BuildingWand.holding(context.getPlayer());
    }

    @Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (!BuildingWand.holding(player)) return 0;
        float progress = super.getDestroyProgress(state, player, level, pos);
        var stack = player.getMainHandItem();
        var tool = stack.get(DataComponents.TOOL);
        if (tool == null || stack.getDestroySpeed(state) > 1) return progress;
        float speed = 2;
        for (var rule : tool.rules()) speed = Math.max(speed, rule.speed().orElse(1F));
        return progress * speed;
    }

    // Creative mode can skip mining progress entirely.
    public static void protect(BlockEvent.BreakEvent event) {
        if (event.getState().getBlock() instanceof RoomSeal && !BuildingWand.holding(event.getPlayer())) event.setCanceled(true);
    }
}
