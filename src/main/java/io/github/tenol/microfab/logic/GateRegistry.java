package io.github.tenol.microfab.logic;

import io.github.tenol.microfab.MicroFab;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class GateRegistry {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(MicroFab.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(MicroFab.MOD_ID);
    private static final Map<GateKind,DeferredBlock<GateBlock>> GATES=new EnumMap<>(GateKind.class);
    private static final Map<GateKind,DeferredItem<?>> ICONS=new EnumMap<>(GateKind.class);
    static {
        for(GateKind kind:GateKind.values()){
            var gate=BLOCKS.registerBlock(kind.id(),p->new GateBlock(p,kind),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE_SLAB).noOcclusion()
                            .isRedstoneConductor((s,l,p)->false));
            GATES.put(kind,gate);
            ICONS.put(kind,ITEMS.registerSimpleBlockItem(gate));
        }
    }
    public static final DeferredBlock<DffBlock> DFF=BLOCKS.registerBlock("dff_gate",DffBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE_SLAB).noOcclusion()
                    .isRedstoneConductor((s,l,p)->false));
    private static final DeferredItem<?> DFF_ITEM=ITEMS.registerSimpleBlockItem(DFF);
    public static final DeferredBlock<DffBlock> TFF=BLOCKS.registerBlock("tff_gate",p->new DffBlock(p,DffBlock.Kind.T),
            BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE_SLAB).noOcclusion().isRedstoneConductor((s,l,p)->false));
    public static final DeferredBlock<DffBlock> DFF_R=BLOCKS.registerBlock("dff_r_gate",p->new DffBlock(p,DffBlock.Kind.R),
            BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE_SLAB).noOcclusion().isRedstoneConductor((s,l,p)->false));
    public static final DeferredBlock<RsDffBlock> DFF_RS=BLOCKS.registerBlock("dff_rs_gate",RsDffBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE_SLAB).noOcclusion().isRedstoneConductor((s,l,p)->false)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    private static final DeferredItem<?> TFF_ITEM=ITEMS.registerSimpleBlockItem(TFF);
    private static final DeferredItem<?> DFF_R_ITEM=ITEMS.registerSimpleBlockItem(DFF_R);
    private static final DeferredItem<?> DFF_RS_ITEM=ITEMS.registerSimpleBlockItem(DFF_RS);
    public static GateBlock gate(GateKind kind){return GATES.get(kind).get();}
    public static void register(IEventBus bus){BLOCKS.register(bus);ITEMS.register(bus);}
    public static void creative(CreativeModeTab.Output output){
        for(GateKind kind:GateKind.values())output.accept(ICONS.get(kind).get());
        output.accept(DFF_ITEM.get());
        output.accept(TFF_ITEM.get());output.accept(DFF_R_ITEM.get());output.accept(DFF_RS_ITEM.get());
    }
}
