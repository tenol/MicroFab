package io.github.tenol.microfab;

import io.github.tenol.microfab.wiring.WireRegistry;
import io.github.tenol.microfab.logic.GateRegistry;
import io.github.tenol.microfab.platform.PlatformBlock;
import io.github.tenol.microfab.port.IoBlock;
import io.github.tenol.microfab.port.IoMenu;
import io.github.tenol.microfab.sv.*;
import io.github.tenol.microfab.chip.*;
import net.minecraft.core.component.DataComponentType;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;

import io.github.tenol.microfab.reactor.ReactorPanelBlock;
import io.github.tenol.microfab.czochralski.*;
import com.simibubi.create.api.stress.BlockStressValues;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import io.github.tenol.microfab.reactor.ReactorMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;
import io.github.tenol.microfab.reactor.ReactorPanelBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@Mod(MicroFab.MOD_ID)
public final class MicroFab {
    public static final String MOD_ID = "microfab";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    private static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<ReactorMenu>> REACTOR_MENU =
            MENUS.register("reactor", () -> new MenuType<>(ReactorMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<CrystalMenu>> CRYSTAL_MENU =
            MENUS.register("czochralski", () -> new MenuType<>(CrystalMenu::new, FeatureFlags.DEFAULT_FLAGS));
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,MOD_ID);
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<SvSource>> SV_SOURCE=
            COMPONENTS.register("sv_source",()->DataComponentType.<SvSource>builder().persistent(SvSource.CODEC).networkSynchronized(SvSource.STREAM).build());
    public static final DeferredItem<Item> SV_SHEET=ITEMS.register("sv_sheet",()->new SvSheetItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<MenuType<?>,MenuType<GeneratorMenu>> SV_MENU=
            MENUS.register("sv_generator",()->new MenuType<>(GeneratorMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredBlock<GeneratorBlock> SV_GENERATOR=BLOCKS.registerBlock("sv_generator",GeneratorBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredItem<?> SV_GENERATOR_ITEM=ITEMS.registerSimpleBlockItem(SV_GENERATOR);
    public static final DeferredBlock<FabricatorBlock> FABRICATOR=BLOCKS.registerBlock("fabricator",FabricatorBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK));
    public static final DeferredItem<?> FABRICATOR_ITEM=ITEMS.registerSimpleBlockItem(FABRICATOR);
    public static final DeferredBlock<ChipBlock> CHIP=BLOCKS.registerBlock("silicon_chip",ChipBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().isRedstoneConductor((s,l,p)->false)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredItem<?> CHIP_ITEM=ITEMS.registerSimpleBlockItem(CHIP,new Item.Properties().stacksTo(1));
    public static final DeferredBlock<MultiplexerBlock> MUX=BLOCKS.registerBlock("multiplexer",p->new MultiplexerBlock(p,false),
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().isRedstoneConductor((s,l,p)->false)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredBlock<MultiplexerBlock> DEMUX=BLOCKS.registerBlock("demultiplexer",p->new MultiplexerBlock(p,true),
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().isRedstoneConductor((s,l,p)->false)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredItem<?> MUX_ITEM=ITEMS.registerSimpleBlockItem(MUX);
    public static final DeferredItem<?> DEMUX_ITEM=ITEMS.registerSimpleBlockItem(DEMUX);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ChipEntity>> CHIP_BE=BLOCK_ENTITIES.register("silicon_chip",
            ()->BlockEntityType.Builder.of(ChipEntity::new,CHIP.get(),MUX.get(),DEMUX.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<SelectorMenu>> SELECTOR_MENU=
            MENUS.register("selector",()->new MenuType<>(SelectorMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<IoMenu>> IO_MENU =
            MENUS.register("io",()->new MenuType<>(IoMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredBlock<IoBlock> IO = BLOCKS.registerBlock("io_port",IoBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.POLISHED_ANDESITE)
                    .isRedstoneConductor((s,l,p)->false).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredItem<?> IO_ITEM=ITEMS.registerSimpleBlockItem(IO);
    public static final DeferredBlock<PlatformBlock> PLATFORM = BLOCKS.registerBlock("platform_block", PlatformBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.POLISHED_ANDESITE)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredItem<?> PLATFORM_ITEM = ITEMS.registerSimpleBlockItem(PLATFORM);
    public static final DeferredItem<Item> MONOCRYSTALLINE_INGOT = ITEMS.registerSimpleItem("monocrystalline_ingot");
    public static final DeferredItem<Item> RAW_SILICON_WAFER = ITEMS.registerSimpleItem("raw_silicon_wafer");
    public static final DeferredItem<Item> CLEANED_SILICON_WAFER = ITEMS.registerSimpleItem("cleaned_silicon_wafer");
    public static final DeferredItem<Item> SILICON_WAFER = ITEMS.registerSimpleItem("silicon_wafer");
    public static final DeferredBlock<CrystalPanelBlock> CRYSTAL_PANEL = BLOCKS.registerBlock(
            "czochralski_access_panel", CrystalPanelBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK));
    public static final DeferredBlock<CrystalCoreBlock> CRYSTAL_CORE = BLOCKS.registerBlock(
            "czochralski_core", CrystalCoreBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredItem<?> CRYSTAL_PANEL_ITEM = ITEMS.registerSimpleBlockItem(CRYSTAL_PANEL);
    public static final DeferredItem<?> CRYSTAL_CORE_ITEM = ITEMS.registerSimpleBlockItem(CRYSTAL_CORE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrystalCoreEntity>> CRYSTAL_CORE_BE =
            BLOCK_ENTITIES.register("czochralski_core", () ->
                    BlockEntityType.Builder.of(CrystalCoreEntity::new, CRYSTAL_CORE.get()).build(null));

    public static final DeferredItem<Item> QUARTZ_POWDER = ITEMS.registerSimpleItem("quartz_powder");
    public static final DeferredItem<Item> COAL_POWDER = ITEMS.registerSimpleItem("coal_powder");
    public static final DeferredItem<Item> TECHNICAL_SILICON = ITEMS.registerSimpleItem("technical_silicon");
    public static final DeferredItem<Item> POLYCRYSTALLINE_SILICON = ITEMS.registerSimpleItem("polycrystalline_silicon");
    public static final DeferredItem<Item> LOW_GRADE_MONOCRYSTALLINE_INGOT = ITEMS.registerSimpleItem("low_grade_monocrystalline_ingot");

    public static final DeferredBlock<ReactorPanelBlock> REACTOR_PANEL = BLOCKS.registerBlock(
            "reactor_access_panel", ReactorPanelBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredItem<?> REACTOR_PANEL_ITEM = ITEMS.registerSimpleBlockItem(REACTOR_PANEL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorPanelBlockEntity>> REACTOR_PANEL_BE =
            BLOCK_ENTITIES.register("reactor_access_panel", () ->
                    BlockEntityType.Builder.of(ReactorPanelBlockEntity::new, REACTOR_PANEL.get()).build(null));

    public static final DeferredHolder<FluidType, FluidType> CLEANING_REAGENT_TYPE = FLUID_TYPES.register(
            "cleaning_reagent", () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid_type.microfab.cleaning_reagent")
                    .density(1000).viscosity(1000).temperature(300)
                    .canSwim(true).canDrown(true).canConvertToSource(false)
                    .sound(net.neoforged.neoforge.common.SoundActions.BUCKET_FILL, net.minecraft.sounds.SoundEvents.BUCKET_FILL)
                    .sound(net.neoforged.neoforge.common.SoundActions.BUCKET_EMPTY, net.minecraft.sounds.SoundEvents.BUCKET_EMPTY)));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CLEANING_REAGENT = FLUIDS.register(
            "cleaning_reagent", () -> new BaseFlowingFluid.Source(reagentProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_CLEANING_REAGENT = FLUIDS.register(
            "flowing_cleaning_reagent", () -> new BaseFlowingFluid.Flowing(reagentProperties()));
    public static final DeferredBlock<LiquidBlock> CLEANING_REAGENT_BLOCK = BLOCKS.register(
            "cleaning_reagent", () -> new LiquidBlock(CLEANING_REAGENT.get(),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)));
    public static final DeferredItem<BucketItem> CLEANING_REAGENT_BUCKET = ITEMS.register(
            "cleaning_reagent_bucket", () -> new BucketItem(CLEANING_REAGENT.get(),
                    new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MICROFAB_TAB =
            TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.microfab.main"))
                    .icon(() -> new ItemStack(MONOCRYSTALLINE_INGOT.get()))
                    .displayItems((params, output) -> {
                        output.accept(QUARTZ_POWDER.get());
                        output.accept(COAL_POWDER.get());
                        output.accept(TECHNICAL_SILICON.get());
                        output.accept(POLYCRYSTALLINE_SILICON.get());
                        output.accept(LOW_GRADE_MONOCRYSTALLINE_INGOT.get());
                        output.accept(MONOCRYSTALLINE_INGOT.get());
                        output.accept(RAW_SILICON_WAFER.get());
                        output.accept(CLEANED_SILICON_WAFER.get());
                        output.accept(SILICON_WAFER.get());
                        output.accept(CLEANING_REAGENT_BUCKET.get());
                        output.accept(REACTOR_PANEL_ITEM.get());
                        output.accept(CRYSTAL_PANEL_ITEM.get());
                        output.accept(CRYSTAL_CORE_ITEM.get());
                        WireRegistry.creative(output);
                        GateRegistry.creative(output);
                        output.accept(PLATFORM_ITEM.get());
                        output.accept(IO_ITEM.get());
                        output.accept(SV_GENERATOR_ITEM.get());
                        output.accept(FABRICATOR_ITEM.get());
                        output.accept(MUX_ITEM.get());
                        output.accept(DEMUX_ITEM.get());
                        ItemStack emptySheet=new ItemStack(SV_SHEET.get());
                        emptySheet.set(SV_SOURCE.get(),new SvSource("module main();\nendmodule\n"));
                        output.accept(emptySheet);
                    }).build());

    private static BaseFlowingFluid.Properties reagentProperties() {
        return new BaseFlowingFluid.Properties(CLEANING_REAGENT_TYPE, CLEANING_REAGENT, FLOWING_CLEANING_REAGENT)
                .block(CLEANING_REAGENT_BLOCK).bucket(CLEANING_REAGENT_BUCKET)
                .slopeFindDistance(4).levelDecreasePerBlock(1).tickRate(5).explosionResistance(100);
    }

    public MicroFab(IEventBus modBus) {
        WireRegistry.register(modBus);
        GateRegistry.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        FLUID_TYPES.register(modBus);
        FLUIDS.register(modBus);
        MENUS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener(SvPackets::register);
        TABS.register(modBus);
        modBus.addListener((RegisterTicketControllersEvent event)->event.register(PlatformBlock.TICKETS));
        modBus.addListener(this::setup);
        modBus.addListener(this::registerCapabilities);
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, REACTOR_PANEL_BE.get(),
                (be, side) -> be.itemPort(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, REACTOR_PANEL_BE.get(),
                (be, side) -> be.fluidPort(side));
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> BlockStressValues.IMPACTS.register(CRYSTAL_CORE.get(), () -> 32.0));
    }
}
