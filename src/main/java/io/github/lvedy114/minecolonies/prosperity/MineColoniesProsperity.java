package io.github.lvedy114.minecolonies.prosperity;

import com.ldtteam.structurize.storage.SurvivalBlueprintHandlers;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyFounding;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.ColonyLink;
import io.github.lvedy114.minecolonies.prosperity.compat.minecolonies.HousePlacement;
import io.github.lvedy114.minecolonies.prosperity.config.ProsperityConfig;
import io.github.lvedy114.minecolonies.prosperity.core.BuildingWand;
import io.github.lvedy114.minecolonies.prosperity.core.RoomSeal;
import io.github.lvedy114.minecolonies.prosperity.core.SettlementTypes;
import io.github.lvedy114.minecolonies.prosperity.housing.SpecialBlocks;
import io.github.lvedy114.minecolonies.prosperity.mixin.WorkOrderAccess;
import io.github.lvedy114.minecolonies.prosperity.network.AreaPackets;
import io.github.lvedy114.minecolonies.prosperity.network.AreaVisibility;
import io.github.lvedy114.minecolonies.prosperity.upgrade.CreativeBuilderChest;
import io.github.lvedy114.minecolonies.prosperity.upgrade.GodMode;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeRecipes;
import io.github.lvedy114.minecolonies.prosperity.upgrade.UpgradeWork;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(MineColoniesProsperity.MOD_ID)
public final class MineColoniesProsperity {
    public static final String MOD_ID = "minecolonies_prosperity";

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    public static final DeferredItem<BuildingWand> WAND = ITEMS.register("building_wand", BuildingWand::new);

    public static final DeferredBlock<RoomSeal> ROOM_SEAL = BLOCKS.register("room_seal", RoomSeal::new);

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredBlock<CreativeBuilderChest> CHEST = BLOCKS.register("creative_builder_chest", CreativeBuilderChest::new);
    public static final Supplier<BlockEntityType<CreativeBuilderChest.Source>> CHEST_ENTITY = ENTITIES.register("creative_builder_chest",
            () -> BlockEntityType.Builder.of(CreativeBuilderChest.Source::new, CHEST.get()).build(null));

    public MineColoniesProsperity(IEventBus bus, ModContainer container) {
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            WorkOrderAccess.prosperity$register(MOD_ID + ":upgrade", UpgradeWork.class, UpgradeWork.View.class);
            SurvivalBlueprintHandlers.registerHandler(new HousePlacement());
            IMinecoloniesAPI.getInstance().getEventBus().subscribe(ColonyCreatedModEvent.class, ColonyFounding::created);
        }));
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        ITEMS.register("creative_builder_chest", () -> new BlockItem(CHEST.get(), new Item.Properties()));
        ITEMS.register("room_seal", () -> new BlockItem(ROOM_SEAL.get(), new Item.Properties()));
        bus.addListener(AreaPackets::register);
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.minecolonies_prosperity"))
                .icon(WAND::toStack).displayItems((params, output) -> {
                    output.accept(WAND.get());
                    output.accept(ROOM_SEAL.get());
                    output.accept(CHEST.get());
                    output.accept(ModBlocks.blockHutTownHall);
                    output.accept(ModBlocks.blockHutHome);
                    output.accept(ModBlocks.blockHutBuilder);
                }).build());
        ITEMS.register(bus);
        TABS.register(bus);
        container.registerConfig(ModConfig.Type.SERVER, ProsperityConfig.SERVER);
        var events = NeoForge.EVENT_BUS;
        events.addListener((AddReloadListenerEvent event) -> {
            event.addListener(new SettlementTypes());
            event.addListener(new SpecialBlocks());
            event.addListener(new UpgradeRecipes());
        });
        events.addListener(GodMode::register);
        events.addListener(RoomSeal::protect);
        events.addListener(EventPriority.HIGH, BuildingWand::useHut);
        events.addListener(EventPriority.LOWEST, ColonyFounding::placed);
        events.addListener(ColonyLink::tick);
        events.addListener(AreaVisibility::tick);
        events.addListener(AreaVisibility::changedDimension);
        events.addListener(ColonyFounding::unload);
    }
}
