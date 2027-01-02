package io.github.tenol.microfab.chip;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class SelectorMenu extends AbstractContainerMenu {
    private final ServerLevel level;
    private final BlockPos pos;
    private final ContainerData data;
    public SelectorMenu(int id,Inventory inv){this(id,inv,null,BlockPos.ZERO);}
    public SelectorMenu(int id,Inventory inv,ServerLevel level,BlockPos pos){
        super(MicroFab.SELECTOR_MENU.get(),id);this.level=level;this.pos=pos;
        data=level==null?new SimpleContainerData(2):new ContainerData(){
            public int get(int i){
                var state=level.getBlockState(pos);
                if(!(state.getBlock() instanceof MultiplexerBlock mux))return 0;
                return i==0?state.getValue(MultiplexerBlock.SELECT_BITS):mux.demux()?1:0;
            }
            public void set(int i,int val){}
            public int getCount(){return 2;}
        };
        addDataSlots(data);
    }
    public int bits(){return Math.max(1,Math.min(4,data.get(0)));}
    public boolean demux(){return data.get(1)!=0;}
    @Override public boolean stillValid(Player p){
        return level==null||level.getBlockState(pos).getBlock() instanceof MultiplexerBlock&&p.distanceToSqr(pos.getCenter())<=64;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    @Override public boolean clickMenuButton(Player p,int id){
        if(level==null||!stillValid(p)||id<1||id>4)return false;
        if(level.getBlockState(pos).getBlock() instanceof MultiplexerBlock mux&&mux.configure(level,pos,id)){
            broadcastChanges();return true;
        }
        return false;
    }
}
