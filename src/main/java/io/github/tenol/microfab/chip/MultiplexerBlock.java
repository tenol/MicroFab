package io.github.tenol.microfab.chip;

import io.github.tenol.microfab.logic.GateBlock;
import io.github.tenol.microfab.wiring.WireNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.HitResult;
import java.util.*;

/** 16-way selector with LSB-first dye-channel address; same tick behavior as a chip. */
public final class MultiplexerBlock extends ChipBlock {
    public static final IntegerProperty SELECT_BITS=IntegerProperty.create("select_bits",1,4);
    private final boolean demux;
    private final String[] hdls=new String[5];
    public MultiplexerBlock(Properties properties,boolean demux){
        super(properties);this.demux=demux;
        registerDefaultState(defaultBlockState().setValue(SELECT_BITS,4));
        for(int bits=1;bits<=4;bits++)hdls[bits]=source(demux,bits);
    }
    public String hdl(int bits){return hdls[bits];}
    public boolean demux(){return demux;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        super.createBlockStateDefinition(builder);builder.add(SELECT_BITS);
    }
    public static String source(boolean demux){return source(demux,4);}
    public static String source(boolean demux,int bits){
        if(bits<1||bits>4)throw new IllegalArgumentException("Select width");
        List<String> ports=new ArrayList<>(),terms=new ArrayList<>(),assignments=new ArrayList<>();
        String[] selects=new String[bits];
        for(int i=0;i<bits;i++){selects[i]="west_"+DyeColor.byId(i).getName();ports.add("input wire "+selects[i]);}
        ports.add(demux?"input wire south":"output wire north");
        for(int i=0;i<(1<<bits);i++){
            String pin=(demux?"north_":"south_")+DyeColor.byId(i).getName();
            ports.add((demux?"output wire ":"input wire ")+pin);
            List<String> clauses=new ArrayList<>();
            for(int bit=0;bit<bits;bit++)clauses.add(((i&(1<<bit))==0?"~":"")+selects[bit]);
            clauses.add(demux?"south":pin);
            String term="("+String.join(" & ",clauses)+")";
            if(demux)assignments.add("assign "+pin+" = "+term+";");else terms.add(term);
        }
        if(!demux)assignments.add("assign north = "+String.join(" | ",terms)+";");
        return "module main("+String.join(", ",ports)+");\n"+String.join("\n",assignments)+"\nendmodule\n";
    }
    public boolean configure(ServerLevel level,BlockPos pos,int bits){
        BlockState s=level.getBlockState(pos);
        if(!s.is(this)||bits<1||bits>4)return false;
        if(s.getValue(SELECT_BITS)!=bits){
            level.setBlock(pos,s.setValue(SELECT_BITS,bits),Block.UPDATE_ALL);
            if(level.getBlockEntity(pos) instanceof ChipEntity e)e.selectorChanged();
            WireNetwork.markAround(level,pos);
        }
        return true;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(level instanceof ServerLevel server)player.openMenu(new SimpleMenuProvider(
            (id,inv,p)->new SelectorMenu(id,inv,server,pos),Component.translatable(getDescriptionId())));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(GateBlock.FACING,c.getHorizontalDirection());}
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder params){return List.of(new ItemStack(this));}
    @Override public ItemStack getCloneItemStack(BlockState s,HitResult hit,LevelReader l,BlockPos pos,Player p){return new ItemStack(this);}
}
