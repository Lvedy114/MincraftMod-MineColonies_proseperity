package io.github.lvedy114.minecolonies.prosperity.core;

import com.ldtteam.structurize.items.ItemBuildTool;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.network.OpenHelper;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Start at the same position as ItemBuildTool. The server supplies the current type list for every use. */
public final class BuildingWand extends ItemBuildTool {
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) OpenHelper.send(server, null);
        return InteractionResultHolder.success(player.getItemInHand(hand));
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer server)
            OpenHelper.send(server, context.getClickedPos().relative(context.getClickedFace()));
        return InteractionResult.SUCCESS;
    }

    public static BlockState placementState(Block block, Direction direction) {
        var state = block.defaultBlockState();
        var facing = BlockStateProperties.HORIZONTAL_FACING;
        return state.hasProperty(facing) ? state.setValue(facing, direction) : state;
    }

    public static boolean holding(Player player) {
        return player != null && player.isHolding(MineColoniesProsperity.WAND.get());
    }

    public static void useHut(PlayerInteractEvent.RightClickBlock event) {
        if (event.getItemStack().getItem() instanceof BuildingWand) {
            event.setUseBlock(TriState.FALSE);
        }
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.translatable("prosperity.wand_tip"));
    }
}
