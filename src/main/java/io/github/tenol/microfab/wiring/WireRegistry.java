package io.github.tenol.microfab.wiring;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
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

    public static final DeferredItem<WireItem> WHITE_WIRE =
            ITEMS.register("white_wire",()->new WireItem(new Item.Properties()));
    private WireRegistry() {}
    public static void register(IEventBus bus) {
        BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus);
        NeoForge.EVENT_BUS.addListener(WireNetwork::tick);
    }
    public static void creative(CreativeModeTab.Output output) { output.accept(WHITE_WIRE.get()); }
}
