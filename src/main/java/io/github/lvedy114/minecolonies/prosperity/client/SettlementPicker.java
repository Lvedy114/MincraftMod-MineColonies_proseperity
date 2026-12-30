package io.github.lvedy114.minecolonies.prosperity.client;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.ItemIcon;
import com.ldtteam.blockui.views.ScrollingList;
import com.ldtteam.structurize.client.gui.AbstractWindowSkeleton;
import com.ldtteam.structurize.client.gui.WindowExtendedBuildTool;
import com.ldtteam.structurize.client.gui.WindowSwitchPack;
import com.ldtteam.structurize.network.messages.BuildToolPlacementMessage;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.blocks.ModBlocks;
import io.github.lvedy114.minecolonies.prosperity.MineColoniesProsperity;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HousePlacement;
import io.github.lvedy114.minecolonies.prosperity.mixin.BuildToolAccess;
import io.github.lvedy114.minecolonies.prosperity.network.OpenHelper;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import static com.ldtteam.structurize.api.constants.Constants.GROUNDSTYLE_RELATIVE;

/** Top-level choice between house construction and settlement-specific core placement. */
public final class SettlementPicker extends AbstractWindowSkeleton {
    private record Row(ResourceLocation icon, Component label, Runnable action) {}
    private final List<Row> rows = new ArrayList<>();

    public SettlementPicker(OpenHelper options) {
        super(MineColoniesProsperity.id("gui/settlements.xml"));
        rows.add(new Row(ResourceLocation.parse("minecraft:bricks"), Component.translatable("prosperity.houses"), () -> house(options)));
        for (var town : options.towns()) rows.add(new Row(BuiltInRegistries.BLOCK.getKey(ModBlocks.blockHutTownHall), name(town.town(), "core"),
                () -> new CoreTool(options, town).open()));
        var list = findPaneOfTypeByID("towns", ScrollingList.class);
        list.setDataProvider(new ScrollingList.DataProvider() {
            public int getElementCount() { return rows.size(); }
            public void updateElement(int index, Pane row) {
                var choice = rows.get(index);
                row.findPaneOfTypeByID("icon", ItemIcon.class).setItem(new ItemStack(BuiltInRegistries.ITEM.get(choice.icon())));
                row.findPaneOfTypeByID("choose", Button.class).setText(choice.label());
            }
        });
        registerButton("cancel", this::close);
        registerButton("choose", button -> rows.get(list.getListElementIndexByPane(button)).action().run());
    }

    static Component name(ResourceLocation id, String prefix) {
        return Component.translatableWithFallback(id.toLanguageKey(prefix), id.toString());
    }

    private static WeakReference<BlueprintPreviewData> housePreview = new WeakReference<>(null);

    static BlueprintPreviewData activeHouse() {
        var preview = housePreview.get();
        return preview != null && preview == RenderingCache.getBlueprintPreviewData("blueprint")
                && preview.getPos() != null && preview.getBlueprint() != null ? preview : null;
    }

    static boolean resumeHouse(OpenHelper options) {
        if (activeHouse() == null) return false;
        tool(options).open();
        return true;
    }

    private static void house(OpenHelper options) {
        if (StructurePacks.getSelectedPack() == null) new WindowSwitchPack(() -> tool(options)).open();
        else tool(options).open();
    }

    private static WindowExtendedBuildTool tool(OpenHelper options) {
        var tool = new WindowExtendedBuildTool(options.origin(), GROUNDSTYLE_RELATIVE, (window, ignored) -> {
            var preview = RenderingCache.getOrCreateBlueprintPreviewData("blueprint");
            if (!HousePlacement.template(preview.getBlueprint())) return;
            housePreview.clear();
            ((BuildToolAccess) (Object) window).prosperity$place(BuildToolPlacementMessage.HandlerType.Survival, HousePlacement.ID);
        }, HousePlacement::template, Minecraft.getInstance().level.registryAccess());
        housePreview = new WeakReference<>(RenderingCache.getOrCreateBlueprintPreviewData("blueprint"));
        return tool;
    }
}
