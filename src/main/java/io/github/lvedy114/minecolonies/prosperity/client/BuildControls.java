package io.github.lvedy114.minecolonies.prosperity.client;

import com.ldtteam.blockui.Alignment;
import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.ButtonImage;
import com.ldtteam.blockui.controls.ItemIcon;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.DropDownList;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.gui.WindowBuildBuilding;
import com.minecolonies.core.network.messages.server.colony.building.BuildRequestMessage;
import io.github.lvedy114.minecolonies.prosperity.network.AreaPackets;
import io.github.lvedy114.minecolonies.prosperity.network.CoreView;
import io.github.lvedy114.minecolonies.prosperity.network.RoomView;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import static com.minecolonies.api.util.constant.WindowConstants.*;

/** Binds existing WindowBuildBuilding controls. The native window owns layout, scrolling and navigation. */
public final class BuildControls {
    public interface Host { BuildControls prosperity$controls(); }

    private final WindowBuildBuilding window;
    private final IBuildingView building;
    private final Button build, edit, show, roomButton, pickup;
    private final DropDownList builderList;
    private final ScrollingList resources;
    private RoomPanel room;
    private CoreView view;
    private int ticks;
    private HouseMaterials materials;

    public BuildControls(WindowBuildBuilding window, IBuildingView building, List<Tuple<String, BlockPos>> builders) {
        this.window = window;
        this.building = building;
        window.findPaneByID(BUTTON_NEXT_STYLE_ID).hide();
        window.findPaneByID(DROPDOWN_STYLE_ID).hide();
        resources = window.findPaneOfTypeByID(LIST_RESOURCES, ScrollingList.class);
        builderList = window.findPaneOfTypeByID(DROPDOWN_BUILDER_ID, DropDownList.class);
        pickup = window.findPaneOfTypeByID(BUTTON_PICKUP_BUILDING, Button.class);
        pickup.setAlignment(Alignment.TOP_LEFT);
        pickup.setPosition(4, 0);
        pickup.hide();
        builderList.setPosition(266, 0);
        roomButton = window.findPaneOfTypeByID(BUTTON_PREVIOUS_STYLE_ID, Button.class);
        roomButton.setAlignment(Alignment.TOP_LEFT);
        roomButton.setPosition(135, 0);
        roomButton.setSize(129, 17);
        if (roomButton instanceof ButtonImage image)
            image.setImage(ResourceLocation.parse("minecolonies:textures/gui/builderhut/builder_button_medium_large.png"));
        roomButton.hide();
        window.registerButton(BUTTON_PREVIOUS_STYLE_ID, this::toggleRoom);
        build = window.findPaneOfTypeByID(BUTTON_BUILD, Button.class);
        edit = window.findPaneOfTypeByID(BUTTON_REPAIR, Button.class);
        show = window.findPaneOfTypeByID(BUTTON_DECONSTRUCT_BUILDING, Button.class);
        build.setHoverPane(null);
        build.setVisible(true);
        build.setEnabled(false);
        edit.hide();
        show.hide();
        // The same three native buttons serve as page tabs while the room report is open.
        bind(BUTTON_BUILD, RoomPanel.Page.STRUCTURE, () -> submit(builders));
        bind(BUTTON_REPAIR, RoomPanel.Page.SUMMARY, () -> {
            request(true);
            window.close();
        });
        bind(BUTTON_DECONSTRUCT_BUILDING, RoomPanel.Page.INTERIOR, () -> {
            AreaOverlay.toggle(view);
            window.close();
        });
        request(false);
    }

    private void bind(String id, RoomPanel.Page page, Runnable action) {
        window.registerButton(id, () -> {
            if (view == null) return;
            if (room == null) action.run();
            else if (room.gap() == null) select(page);
            else if (BUTTON_BUILD.equals(id)) {
                AreaOverlay.locateGap(room.gap());
                window.close();
            }
        });
    }

    private void submit(List<Tuple<String, BlockPos>> builders) {
        if (!build.isEnabled()) return;
        build.setEnabled(false);
        if (view.house() != null) {
            PacketDistributor.sendToServer(new AreaPackets.CancelHouse(view.pos(), view.instance(), view.house().id()));
        } else {
            int index = builderList.getSelectedIndex();
            var builder = index > 0 && index < builders.size() ? builders.get(index).getB() : BlockPos.ZERO;
            new BuildRequestMessage(building, BuildRequestMessage.Mode.BUILD, builder).sendToServer();
        }
        building.openGui(false);
    }

    private void toggleRoom() {
        if (view == null || view.area() == null) return;
        if (room == null) {
            pickup.hide();
            room = new RoomPanel(view);
            roomButton.setText(label("room.back"));
            builderList.hide();
            select(RoomPanel.Page.SUMMARY);
            room.refresh();
        } else {
            room = null;
            resources.setScrollY(0);
            view = null;
            roomButton.hide();
            for (var button : List.of(edit, build, show)) button.hide();
            display(List.of());
            request(false);
        }
    }

    private void select(RoomPanel.Page page) {
        room.select(page);
        resources.setScrollY(0);
        renderRoom();
    }

    private void renderRoom() {
        if (room.gap() != null) {
            edit.hide();
            show.hide();
            build.show();
            build.setEnabled(true);
            build.setText(label("room.locate"));
        } else {
            tab(edit, RoomPanel.Page.SUMMARY, room.page());
            tab(build, RoomPanel.Page.STRUCTURE, room.page());
            tab(show, RoomPanel.Page.INTERIOR, room.page());
        }
        display(room.lines());
    }

    private static void tab(Button button, RoomPanel.Page page, RoomPanel.Page current) {
        button.show();
        button.setEnabled(page != current);
        button.setText(label("room.tab_" + page.name().toLowerCase(Locale.ROOT)));
    }

    private void request(boolean area) {
        PacketDistributor.sendToServer(new AreaPackets.Query(building.getID(), area));
    }

    public void tick() {
        if (view == null) return;
        if (room != null) {
            if (++ticks % 40 == 0) room.refresh();
            return;
        }
        if (++ticks % 20 == 0) request(false);
        if (materials != null) materials.tick(this::showHouseCosts);
    }

    private static BuildControls current() {
        return Minecraft.getInstance().screen instanceof BOScreen screen && screen.getWindow() instanceof Host host
                ? host.prosperity$controls() : null;
    }

    public static void receive(CoreView view) {
        var controls = current();
        if (controls != null && controls.room == null && controls.building.getID().equals(view.pos())
                && controls.building.getColony().getID() == view.settlementId()) controls.update(view);
    }

    public static void receive(RoomView result) {
        var controls = current();
        if (controls == null || controls.room == null || !controls.view.instance().equals(result.instance())) return;
        if (result.report() == null) controls.window.close();
        else if (controls.room.update(result.report())) controls.renderRoom();
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("prosperity." + key, args);
    }

    record Line(ItemStack icon, Component text) {
        static Line cost(ItemStack stack, int count, int missing) {
            var name = stack.getHoverName();
            var text = missing < 0 ? name.copy().append(" × " + count) : label("cost", name, count, missing);
            return new Line(stack.copyWithCount(1), text);
        }
    }

    private void update(CoreView next) {
        show.setText(label(AreaOverlay.showing(next) ? "hide_area" : "show_area"));
        if (next.equals(view)) return;
        var previous = view;
        view = next;
        pickup.setVisible(view.editable() && view.house() == null
                && view.action() != CoreView.Action.BUILDING && (building.getBuildingLevel() == 0 || building.isDeconstructed()));
        roomButton.setVisible(view.area() != null);
        roomButton.setText(label("room.button"));
        edit.setEnabled(true);
        show.setEnabled(true);
        build.show();
        build.setEnabled(view.enabled());
        build.setText(label(view.action().name().toLowerCase(Locale.ROOT)));
        edit.setVisible(view.area() != null && view.editable());
        edit.setText(label("set_area"));
        show.setVisible(view.area() != null);
        builderList.setVisible(view.house() == null);

        if (view.house() != null) {
            if (previous == null || !view.house().equals(previous.house())) {
                display(List.of());
                materials = new HouseMaterials(Minecraft.getInstance().level, view.pos(), view.house());
            }
            return;
        }
        materials = null;
        display(view.costs().stream().map(cost -> Line.cost(BuiltInRegistries.ITEM.get(cost.item()).getDefaultInstance(),
                cost.required(), cost.missing())).toList());
    }

    private void showHouseCosts(List<ItemStack> items) {
        display(items.stream().map(stack -> Line.cost(stack, stack.getCount(), -1)).toList());
    }

    private void display(List<Line> lines) {
        resources.setDataProvider(new ScrollingList.DataProvider() {
            public int getElementCount() { return lines.size(); }
            public void updateElement(int index, Pane row) {
                var line = lines.get(index);
                row.findPaneOfTypeByID(RESOURCE_ICON, ItemIcon.class).setItem(line.icon());
                row.findPaneOfTypeByID(RESOURCE_NAME, Text.class).setText(line.text());
                row.findPaneOfTypeByID(RESOURCE_QUANTITY_MISSING, Text.class).setText(Component.empty());
            }
        });
        resources.refreshElementPanes();
    }
}
