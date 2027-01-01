package io.github.tenol.microfab.wiring;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.DyeColor;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.*;


public final class WireRegistry {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MicroFab.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MicroFab.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MicroFab.MOD_ID);
    public static final DeferredBlock<WiringBlock> BLOCK = BLOCKS.registerBlock("wiring", WiringBlock::new,
            BlockBehaviour.Properties.of().noCollission().noOcclusion().strength(.2f).sound(SoundType.METAL));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<WiringEntity>> ENTITY =
            ENTITIES.register("wiring", () -> BlockEntityType.Builder.of(WiringEntity::new,BLOCK.get()).build(null));

    private static final Map<DyeColor,DeferredItem<WireItem>> WIRES=new EnumMap<>(DyeColor.class);
    static {
        for(DyeColor color:DyeColor.values())
            WIRES.put(color,ITEMS.register(color.getName()+"_wire",()->new WireItem(new Item.Properties(),color,false)));
    }
    private static final Map<DyeColor,DeferredItem<WireItem>> BUSES=new EnumMap<>(DyeColor.class);
    static {
        for(DyeColor color:DyeColor.values())
            BUSES.put(color,ITEMS.register(color.getName()+"_bus",()->new WireItem(new Item.Properties(),color,true)));
    }
    public static final DeferredItem<WireItem> UNIVERSAL_BUS=
            ITEMS.register("universal_bus",()->new WireItem(new Item.Properties(),null,true));
    public static WireItem bus(DyeColor color){return color==null?UNIVERSAL_BUS.get():BUSES.get(color).get();}
    public static final DeferredItem<WireItem> WHITE_WIRE=WIRES.get(DyeColor.WHITE);
    public static final DeferredItem<WireItem> BARE_WIRE=ITEMS.register("bare_wire",()->new WireItem(new Item.Properties(),null,false));
    public static WireItem item(DyeColor color){return color==null?BARE_WIRE.get():WIRES.get(color).get();}
    private WireRegistry() {}
    public static void register(IEventBus bus) {
        BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus);
        NeoForge.EVENT_BUS.addListener(WireNetwork::tick);
    }
    public static void creative(CreativeModeTab.Output output) { for(DyeColor color:DyeColor.values())output.accept(item(color));
        output.accept(BARE_WIRE.get());output.accept(UNIVERSAL_BUS.get());for(DyeColor color:DyeColor.values())output.accept(bus(color)); }
}
