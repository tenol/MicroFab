package io.github.tenol.microfab.port;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.GateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class IoMenu extends AbstractContainerMenu {
    private final ServerLevel level;
    private final BlockPos pos;
    private final ContainerData data;
    private int error;
    public IoMenu(int id,Inventory inv){this(id,inv,null,BlockPos.ZERO);}
    public IoMenu(int id,Inventory inv,ServerLevel level,BlockPos pos){
        super(MicroFab.IO_MENU.get(),id);this.level=level;this.pos=pos;
        data=level==null?new SimpleContainerData(4):new ContainerData(){
            public int get(int i){
                BlockState s=level.getBlockState(pos);
                if(!(s.getBlock() instanceof IoBlock))return 0;
                return switch(i){case 0->s.getValue(IoBlock.OUTPUT)?1:0;case 1->s.getValue(IoBlock.CHANNEL);
                    case 2->s.getValue(GateBlock.FACING).get2DDataValue();case 3->error;default->0;};
            }
            public void set(int i,int v){}
            public int getCount(){return 4;}
        };
        addDataSlots(data);
    }
    public boolean output(){return data.get(0)!=0;}
    public int channel(){return data.get(1);}
    public int facing(){return data.get(2);}
    public boolean error(){return data.get(3)!=0;}
    @Override public boolean stillValid(Player player){
        return level==null||level.getBlockState(pos).is(MicroFab.IO.get())&&player.distanceToSqr(pos.getCenter())<=64;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}
    @Override public boolean clickMenuButton(Player player,int id){
        if(level==null||!stillValid(player))return false;
        int channel=channel();boolean output=output();
        if(id==0&&channel!=IoBlock.FULL_BUS)output=!output;
        else if(id==1)channel=0;
        else if(id==18)channel=channel>0&&channel<IoBlock.FULL_BUS?channel:1;
        else if(id==19)channel=IoBlock.FULL_BUS;
        else if(id>=2&&id<18&&channel>0&&channel<IoBlock.FULL_BUS)channel=id-1;
        else return false;
        error=MicroFab.IO.get().configure(level,pos,channel,output)?0:1;
        broadcastChanges();return true;
    }
}
