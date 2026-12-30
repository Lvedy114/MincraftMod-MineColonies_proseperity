package io.github.lvedy114.minecolonies.prosperity.client;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.placement.AbstractBlueprintIterator;
import com.ldtteam.structurize.placement.BlockPlacementResult;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.storage.ClientFutureProcessor;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.entity.ai.workers.util.IBuilderUndestroyable;
import com.minecolonies.api.util.LoadOnlyStructureHandler;
import io.github.lvedy114.minecolonies.prosperity.network.CoreView;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.level.block.Blocks;

/** One blueprint per open window. Only publish complete scans, never a partial shopping list. */
final class HouseMaterials {
    private static final int REFRESH_TICKS = 100;
    private final BlockPos core;
    private final ClientLevel world;
    private final CoreView.House order;
    private final Object2IntLinkedOpenCustomHashMap<ItemStack> counts =
            new Object2IntLinkedOpenCustomHashMap<>(ItemStackLinkedSet.TYPE_AND_TAG);
    private Blueprint blueprint;
    private StructurePlacer placer;
    private BlockPos cursor;
    private int cooldown;

    HouseMaterials(ClientLevel world, BlockPos core, CoreView.House order) {
        this.world = world;
        this.core = core;
        this.order = order;
        var future = StructurePacks.getBlueprintFuture(order.pack(), order.path(), world.registryAccess());
        ClientFutureProcessor.queueBlueprint(new ClientFutureProcessor.BlueprintProcessingData(future, bp -> blueprint = bp));
    }

    private boolean skip(BlockPos pos) {
        var state = world.getBlockState(pos);
        return pos.equals(core) || state.is(Blocks.BEDROCK) || state.getBlock() instanceof IBuilderUndestroyable;
    }

    void tick(Consumer<List<ItemStack>> display) {
        if (blueprint == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (placer == null) {
            blueprint.setRotationMirror(order.rotation(), world);
            placer = new StructurePlacer(new LoadOnlyStructureHandler(world, core, blueprint, order.rotation()));
            cursor = AbstractBlueprintIterator.NULL_POS;
            counts.clear();
        }

        // Respect Structurize's work limit instead of running all batches on a single frame.
        var step = placer.executeStructureStep(world, null, cursor, StructurePlacer.Operation.GET_RES_REQUIREMENTS,
                () -> placer.getIterator().increment((info, pos, handler) -> skip(pos)), true);
        cursor = step.getIteratorPos();
        var result = step.getBlockResult();
        for (var stack : result.getRequiredItems()) {
            if (!stack.isEmpty()) counts.addTo(stack, stack.getCount());
        }
        if (result.getResult() == BlockPlacementResult.Result.FINISHED) {
            display.accept(counts.object2IntEntrySet().stream()
                    .map(entry -> entry.getKey().copyWithCount(entry.getIntValue())).toList());
            placer = null;
            cooldown = REFRESH_TICKS;
        }
    }
}
