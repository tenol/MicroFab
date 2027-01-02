package io.github.tenol.microfab.chip;

import io.github.tenol.microfab.logic.GateBlock;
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
    private final String hdl;
    public MultiplexerBlock(Properties properties,boolean demux){super(properties);hdl=source(demux);}
    public String hdl(){return hdl;}
    public static String source(boolean demux){
        List<String> ports=new ArrayList<>(),terms=new ArrayList<>(),assignments=new ArrayList<>();
        String[] selects=new String[4];
        for(int i=0;i<4;i++){selects[i]="west_"+DyeColor.byId(i).getName();ports.add("input wire "+selects[i]);}
        ports.add(demux?"input wire south":"output wire north");
        for(int i=0;i<16;i++){
            String pin=(demux?"north_":"south_")+DyeColor.byId(i).getName();
            ports.add((demux?"output wire ":"input wire ")+pin);
            List<String> clauses=new ArrayList<>();
            for(int bit=0;bit<4;bit++)clauses.add(((i&(1<<bit))==0?"~":"")+selects[bit]);
            clauses.add(demux?"south":pin);
            String term="("+String.join(" & ",clauses)+")";
            if(demux)assignments.add("assign "+pin+" = "+term+";");else terms.add(term);
        }
        if(!demux)assignments.add("assign north = "+String.join(" | ",terms)+";");
        return "module main("+String.join(", ",ports)+");\n"+String.join("\n",assignments)+"\nendmodule\n";
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(GateBlock.FACING,c.getHorizontalDirection());}
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder params){return List.of(new ItemStack(this));}
    @Override public ItemStack getCloneItemStack(BlockState s,HitResult hit,LevelReader l,BlockPos pos,Player p){return new ItemStack(this);}
}
