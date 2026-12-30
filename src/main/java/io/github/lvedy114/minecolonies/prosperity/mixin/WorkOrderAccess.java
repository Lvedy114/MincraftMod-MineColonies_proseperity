package io.github.lvedy114.minecolonies.prosperity.mixin;

import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.colony.workorders.IWorkOrderView;
import com.minecolonies.core.colony.workorders.AbstractWorkOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = AbstractWorkOrder.class, remap = false)
public interface WorkOrderAccess {
    @Invoker("addMapping")
    static void prosperity$register(String name, Class<? extends IWorkOrder> order, Class<? extends IWorkOrderView> view) {
        throw new AssertionError();
    }
}
