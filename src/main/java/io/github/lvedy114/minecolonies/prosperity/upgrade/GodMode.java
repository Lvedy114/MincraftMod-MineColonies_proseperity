package io.github.lvedy114.minecolonies.prosperity.upgrade;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class GodMode {
    private static final Set<ServerPlayer> enabled = Collections.newSetFromMap(new WeakHashMap<>());
    private GodMode() {}

    public static boolean active(ServerPlayer player) {
        return player.hasPermissions(2) && enabled.contains(player);
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("prosperity")
                .then(Commands.literal("god").requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            var player = context.getSource().getPlayerOrException();
                            if (!enabled.remove(player)) enabled.add(player);
                            player.sendSystemMessage(Component.translatable(active(player) ? "prosperity.god_on" : "prosperity.god_off"));
                            return 1;
                        })));
    }
}
