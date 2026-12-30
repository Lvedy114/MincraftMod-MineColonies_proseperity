package io.github.lvedy114.minecolonies.prosperity.client;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.ButtonImage;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.util.resloc.OutOfJarResourceLocation;
import com.ldtteam.blockui.views.ScrollingList;
import com.ldtteam.blockui.views.View;
import com.ldtteam.structurize.client.gui.AbstractBlueprintManipulationWindow;
import com.ldtteam.structurize.network.messages.BuildToolPlacementMessage;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import io.github.lvedy114.minecolonies.prosperity.network.OpenHelper;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import static com.ldtteam.structurize.api.constants.Constants.GROUNDSTYLE_RELATIVE;
import static io.github.lvedy114.minecolonies.prosperity.client.SettlementPicker.name;

/** Structurize's build tool layout with the settlement catalog in place of pack folders. */
public final class CoreTool extends AbstractBlueprintManipulationWindow {
    static final String CACHE = "minecolonies_prosperity:core";
    // The native window XML supplies three buttons per row. The first slot is the back button.
    private static final int COLUMNS = 3;
    private final OpenHelper.Option town;
    private final ScrollingList facilities;
    private final Button confirm;
    private final Text path;
    private List<OpenHelper.Entry> choices = List.of();
    private boolean observing;

    private static BlockPos prepare(BlockPos origin) {
        // Keep core movement separate from the house blueprint and its multiplayer sync.
        if (!RenderingCache.hasBlueprint(CACHE)) RenderingCache.queue(CACHE, new BlueprintPreviewData(false));
        return origin;
    }

    CoreTool(OpenHelper options, OpenHelper.Option town) {
        this(options, town, null);
    }

    private CoreTool(OpenHelper options, OpenHelper.Option town, OpenHelper.Entry resume) {
        super("structurize:gui/windowbuildtool.xml", prepare(options.origin()), GROUNDSTYLE_RELATIVE, CACHE);
        this.town = town;
        path = findPaneOfTypeByID("tree", Text.class);
        facilities = findPaneOfTypeByID("subcategories", ScrollingList.class);
        confirm = findPaneOfTypeByID("confirm", Button.class);
        findPaneOfTypeByID("switch", Button.class).setText(Component.translatable("gui.back"));
        registerButton("switch", () -> new SettlementPicker(options).open());
        findPaneByID("settings").hide();
        findPaneByID("tip").hide();

        addCategories();
        for (int col = 0; col < COLUMNS; col++) {
            int column = col;
            registerButton(Integer.toString(col + 1), button -> {
                int index = facilities.getListElementIndexByPane(button) * COLUMNS + column;
                if (index == 0) select(null);
                else if (index <= choices.size()) preview(choices.get(index - 1));
            });
        }
        select(resume == null ? null : resume.category());
        if (resume != null) preview(resume);
    }

    private void addCategories() {
        var categories = new LinkedHashSet<ResourceLocation>();
        for (var entry : town.buildings()) categories.add(entry.category());
        var bar = findPaneOfTypeByID("categories", View.class);
        int i = 0;
        for (var category : categories) {
            var button = new ButtonImage();
            button.setSize(19, 19);
            button.setPosition((180 - 20 * categories.size()) / 2 + 20 * i++, 0);
            button.setID(category.toString());
            button.setImage(icon(category));
            bar.addChild(button);
            PaneBuilders.tooltipBuilder().hoverPane(button).build().setText(name(category, "category"));
            registerButton(button.getID(), () -> select(category));
        }
    }

    public static void open(OpenHelper options) {
        // Native covenant reads the selected pack directly, even for a blueprint-free core.
        StructurePacks.getSelectedPack();
        var pending = PlacementPreview.current();
        if (pending != null) {
            for (var town : options.towns()) {
                if (!town.town().equals(pending.town())) continue;
                for (var entry : town.buildings()) {
                    if (entry.block().equals(pending.block())) {
                        new CoreTool(options, town, entry).open();
                        return;
                    }
                }
            }
        }
        PlacementPreview.reset();
        if (!SettlementPicker.resumeHouse(options)) new SettlementPicker(options).open();
    }

    private MutableComponent categoryPath(ResourceLocation category) {
        return name(town.town(), "core").copy().append(" / ").append(name(category, "category"));
    }

    private void preview(OpenHelper.Entry entry) {
        path.setText(categoryPath(entry.category()).append(" / ").append(name(entry.name(), "core")));
        PlacementPreview.start(town.town(), entry.block());
        findPaneByID("manipulator").show();
    }

    private static ResourceLocation icon(ResourceLocation category) {
        String folder = switch (category.getPath()) {
            case "settlement" -> "infrastructure";
            case "residence" -> "fundamentals";
            case "workplace" -> "craftsmanship";
            default -> category.getPath();
        };
        var pack = StructurePacks.getStructurePack("Caledonia");
        if (pack != null && folder.matches("[a-z0-9_-]+")) {
            var file = pack.getPath().resolve(folder).resolve("icon.png");
            if (Files.isRegularFile(file)) return OutOfJarResourceLocation.of("structurize", file);
        }
        return ResourceLocation.parse("structurize:textures/gui/buildtool/default.png");
    }

    private void select(ResourceLocation category) {
        PlacementPreview.clearTarget();
        confirm.setEnabled(false);
        findPaneByID("manipulator").hide();
        facilities.setVisible(category != null);
        path.setText(category == null ? name(town.town(), "core") : categoryPath(category));
        if (category == null) return;
        choices = town.buildings().stream().filter(entry -> category.equals(entry.category())).toList();
        int rows = Math.ceilDiv(choices.size() + 1, COLUMNS);
        int height = 20 * Math.min(rows, 3);
        facilities.setSize(270, height);
        facilities.setPosition(100, 200 - height);
        facilities.setDataProvider(new ScrollingList.DataProvider() {
            public int getElementCount() { return rows; }
            public void updateElement(int row, Pane pane) {
                for (int i = 0; i < COLUMNS; i++) {
                    int index = row * COLUMNS + i;
                    var b = pane.findPaneOfTypeByID(Integer.toString(i + 1), ButtonImage.class);
                    b.setVisible(index <= choices.size());
                    if (index > choices.size()) continue;
                    b.setImage(ResourceLocation.parse("structurize:textures/gui/buildtool/"
                            + (index == 0 ? "back_medium.png" : "button_medium.png")));
                    b.setText(index == 0 ? Component.empty() : name(choices.get(index - 1).name(), "core"));
                }
            }
        });
        facilities.refreshElementPanes();
    }

    @Override public void onUpdate() {
        super.onUpdate();
        confirm.setEnabled(PlacementPreview.ready());
    }

    @Override public boolean onUnhandledKeyTyped(int ch, int key) {
        if (ch == 0 && getFocus() == null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                observing = PlacementPreview.current() != null;
                close();
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) { cancelClicked(); return true; }
            if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
                RenderingCache.getOrCreateBlueprintPreviewData(CACHE).move(
                        new BlockPos(0, key == GLFW.GLFW_KEY_PAGE_UP ? 1 : -1, 0));
                return true;
            }
        }
        return super.onUnhandledKeyTyped(ch, key);
    }

    @Override protected void cancelClicked() { close(); }

    @Override protected void confirmClicked() {
        PlacementPreview.updatePosition();
        if (PlacementPreview.ready()) {
            PlacementPreview.confirm();
            close();
        }
    }

    @Override protected void handlePlacement(BuildToolPlacementMessage.HandlerType type, String id) {
        confirmClicked();
    }

    @Override public void onClosed() {
        if (!observing) PlacementPreview.reset();
        super.onClosed();
    }
}
