package com.xxsx.earth.forging;

import com.xxsx.earth.forging.client.EarthForgingClient;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ToolMaterial;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(EarthForging.MODID)
public final class EarthForging {
    public static final String MODID = "earth_forging";
    public static final String VERSION = "0.9.6";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<SmithingAnvilMenu>> SMITHING_ANVIL_MENU =
            MENUS.register("smithing_anvil", () -> IMenuTypeExtension.create(SmithingAnvilMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<ForgeHearthMenu>> FORGE_HEARTH_MENU =
            MENUS.register("forge_hearth", () -> IMenuTypeExtension.create(ForgeHearthMenu::new));

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredBlock<ForgeHearthBlock> FORGE_HEARTH =
            BLOCKS.registerBlock("forge_hearth", ForgeHearthBlock::new,
                    props -> props.mapColor(MapColor.DEEPSLATE)
                            .strength(3.5F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.STONE).noOcclusion()
                            .lightLevel(st -> ForgingDisciplineMath.hearthLightEmission(st.getValue(ForgeHearthBlock.HEAT_LEVEL))));
    public static final DeferredItem<BlockItem> FORGE_HEARTH_ITEM = ITEMS.registerSimpleBlockItem(FORGE_HEARTH);

    public static final DeferredBlock<QuenchTroughBlock> QUENCH_TROUGH =
            BLOCKS.registerBlock("quench_trough", QuenchTroughBlock::new,
                    props -> props.mapColor(MapColor.STONE)
                            .strength(3.0F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL).noOcclusion()
                            .lightLevel(st -> switch (st.getValue(QuenchTroughBlock.MEDIUM)) {
                                case LAVA -> 14;
                                case HOLY_WATER, LIQUID_AETHER, SPIRIT_SPRING, RESONANT_FLUX -> 7;
                                default -> 0;
                            }));
    public static final DeferredItem<BlockItem> QUENCH_TROUGH_ITEM = ITEMS.registerSimpleBlockItem(QUENCH_TROUGH);

    public static final DeferredBlock<WorkshopBlocks.BellowsBlock> BELLOWS_BLOCK =
            BLOCKS.registerBlock("bellows_block", WorkshopBlocks.BellowsBlock::new,
                    props -> props.mapColor(MapColor.WOOD).strength(2.5F, 5.0F).sound(SoundType.WOOD).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredItem<BlockItem> BELLOWS_BLOCK_ITEM = ITEMS.registerSimpleBlockItem(BELLOWS_BLOCK);

    public static final DeferredBlock<WorkshopBlocks.SmithingAnvilStationBlock> SMITHING_ANVIL_STATION =
            BLOCKS.registerBlock("smithing_anvil_station", WorkshopBlocks.SmithingAnvilStationBlock::new,
                    props -> props.mapColor(MapColor.METAL).strength(5.0F, 12.0F).sound(SoundType.ANVIL).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredItem<BlockItem> SMITHING_ANVIL_STATION_ITEM = ITEMS.registerSimpleBlockItem(SMITHING_ANVIL_STATION);

    public static final DeferredBlock<WorkshopBlocks.GrindstoneWheelBlock> GRINDSTONE_WHEEL =
            BLOCKS.registerBlock("grindstone_wheel", WorkshopBlocks.GrindstoneWheelBlock::new,
                    props -> props.mapColor(MapColor.STONE).strength(3.2F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredItem<BlockItem> GRINDSTONE_WHEEL_ITEM = ITEMS.registerSimpleBlockItem(GRINDSTONE_WHEEL);

    public static final DeferredItem<ForgingItems.ForgingHammerItem> FORGING_HAMMER =
            ITEMS.registerItem("forging_hammer", ForgingItems.ForgingHammerItem::new,
                    props -> props.stacksTo(1).durability(256));

    public static final DeferredItem<ForgingItems.SmithingTongsItem> SMITHING_TONGS =
            ITEMS.registerItem("smithing_tongs", ForgingItems.SmithingTongsItem::new,
                    props -> props.stacksTo(1).durability(192));

    public static final DeferredItem<ForgingItems.WhetstoneItem> WHETSTONE =
            ITEMS.registerItem("whetstone", ForgingItems.WhetstoneItem::new,
                    props -> props.stacksTo(1).durability(96));

    public static final DeferredItem<ForgingItems.AlloyBilletItem> ALLOY_BILLET =
            ITEMS.registerItem("alloy_billet", ForgingItems.AlloyBilletItem::new,
                    props -> props.stacksTo(16));

    public static final DeferredItem<ForgingItems.CruciblePotItem> CRUCIBLE_POT =
            ITEMS.registerItem("crucible_pot", ForgingItems.CruciblePotItem::new,
                    props -> props.stacksTo(16));

    public static final DeferredItem<ForgingItems.DamascusBilletItem> DAMASCUS_BILLET =
            ITEMS.registerItem("damascus_billet", ForgingItems.DamascusBilletItem::new,
                    props -> props.stacksTo(16));

    public static final DeferredItem<ForgingItems.FluxPowderItem> FLUX_POWDER =
            ITEMS.registerItem("flux_powder", ForgingItems.FluxPowderItem::new,
                    props -> props.stacksTo(64));

    public static final DeferredItem<Item> DAMASCUS_LONGSWORD =
            ITEMS.registerItem("damascus_longsword", ForgingItems.DamascusLongswordItem::new,
                    props -> props.sword(ToolMaterial.DIAMOND, 4.0F, -2.2F).durability(1850));

    public static final DeferredItem<Item> DAMASCUS_WAR_PICK =
            ITEMS.registerItem("damascus_war_pick", ForgingItems.DamascusWarPickItem::new,
                    props -> props.pickaxe(ToolMaterial.DIAMOND, 2.0F, -2.6F).durability(1850));
    public static final DeferredItem<Item> FORGED_BATTLEAXE =
            ITEMS.registerItem("forged_battleaxe", ForgingItems.ForgedBattleaxeItem::new,
                    props -> props.axe(ToolMaterial.DIAMOND, 5.5F, -3.0F).durability(1950));
    public static final DeferredItem<Item> FORGED_DAGGER =
            ITEMS.registerItem("forged_dagger", ForgingItems.ForgedDaggerItem::new,
                    props -> props.sword(ToolMaterial.DIAMOND, 1.5F, -1.4F).durability(1450));
    public static final DeferredItem<Item> FORGED_SPEAR =
            ITEMS.registerItem("forged_spear", ForgingItems.ForgedSpearItem::new,
                    props -> props.sword(ToolMaterial.DIAMOND, 3.0F, -2.4F).durability(1750));

    public static final DeferredItem<ForgingItems.MasterworkPommelItem> MASTERWORK_POMMEL =
            ITEMS.registerItem("masterwork_pommel", ForgingItems.MasterworkPommelItem::new,
                    props -> props.stacksTo(16));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CREATIVE_TAB = TABS.register(
            "earth_forging",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.earth_forging"))
                    .icon(() -> new ItemStack(FORGE_HEARTH_ITEM.get()))
                    .displayItems((params, output) -> {
                        output.accept(FORGE_HEARTH_ITEM.get());
                        output.accept(QUENCH_TROUGH_ITEM.get());
                        output.accept(BELLOWS_BLOCK_ITEM.get());
                        output.accept(SMITHING_ANVIL_STATION_ITEM.get());
                        output.accept(GRINDSTONE_WHEEL_ITEM.get());
                        output.accept(FORGING_HAMMER.get());
                        output.accept(SMITHING_TONGS.get());
                        output.accept(WHETSTONE.get());
                        output.accept(ALLOY_BILLET.get());
                        output.accept(DAMASCUS_BILLET.get());
                        output.accept(CRUCIBLE_POT.get());
                        output.accept(FLUX_POWDER.get());
                        output.accept(MASTERWORK_POMMEL.get());
                        output.accept(DAMASCUS_LONGSWORD.get());
                        output.accept(DAMASCUS_WAR_PICK.get());
                        output.accept(FORGED_BATTLEAXE.get());
                        output.accept(FORGED_DAGGER.get());
                        output.accept(FORGED_SPEAR.get());
                    })
                    .build()
    );

    public EarthForging(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        MENUS.register(modEventBus);
        TABS.register(modEventBus);
        ForgingBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ForgingEnergyBridge.register();
        NeoForge.EVENT_BUS.addListener(ForgingWorldRuntime::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(ForgingWorldRuntime::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(ForgingWorldRuntime::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(ForgingWorldRuntime::onPlayerTickInventoryCooling);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            EarthForgingClient.register(modEventBus);
        }
        LOGGER.info("Earth: Forging v{} initialized (4 synced physical BlockEntity stations + 3D BER + optional JEI, {} curated alloys)",
                VERSION, ForgingAlloyCatalog.all().size());
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
