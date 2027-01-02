package io.github.tenol.microfab.wiring;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import io.github.tenol.microfab.logic.DffBlock;
import io.github.tenol.microfab.logic.GateBlock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;

/** One surface-mounted, analogue redstone conductor. */
public final class WirePart {
    private final DyeColor color;
    private final boolean bus;
    private final int[] power;
    public WirePart(){this(DyeColor.WHITE,false);}
    public WirePart(DyeColor color){this(color,false);}
    public WirePart(DyeColor color,boolean bus){
        this.color=color;this.bus=bus;this.power=new int[bus?16:1];
    }
    public DyeColor color(){return color;}
    public boolean bus(){return bus;}
    public boolean bare(){return !bus&&color==null;}
    /** A bare conductor is a single uncolored channel, separate from the 16 bus channels. */
    public int channel(){return bare()?16:color==null?0:color.getId();}
    public boolean supports(int channel){return bus?channel>=0&&channel<16:channel()==channel;}
    /** Map a connected segment's channel to this segment's channel. */
    public int linkedChannel(int from){return bus?from:channel();}
    public boolean connects(WirePart other){
        if(other==null)return false;
        if(bare()||other.bare())return !bus&&!other.bus;
        if(bus!=other.bus)return true; // a colored wire is a tap of exactly its own signal
        return color==other.color||(bus&&(color==null||other.color==null));
    }
    public int connections;
    public int outerCorners;
    /** Owned external bends whose other arm is a bus. */
    public int cornerBuses;
    public int cornerBare;
    public int power(){
        int max=0;for(int value:power)max=Math.max(max,value);return max;
    }
    public int power(int channel){return supports(channel)?power[bus?channel:0]:0;}
    public boolean setPower(int level){return setPower(bus?0:channel(),level);}
    public boolean setPower(int channel,int level){
        if(!supports(channel))return false;
        int i=bus?channel:0,next=Math.max(0,Math.min(15,level));
        if(power[i]==next)return false;
        power[i]=next;return true;
    }
    public int[] channels(){return power.clone();}
    public ItemStack stack(){return new ItemStack(bus?WireRegistry.bus(color):WireRegistry.item(color));}
    public double width(){return (bus?6:bare()?2:3)/16.0;}
    public double thickness(){return (bus?4:bare()?1:2)/16.0;}
    /** Logic slabs have terminals on their floor plane, not on wall/ceiling wires. */
    public static boolean canContact(int slot,Direction side,BlockState target){
        if(!vanillaSide(slot,side))return false;
        if(target.getBlock() instanceof GateBlock||target.getBlock() instanceof DffBlock||target.getBlock() instanceof io.github.tenol.microfab.port.IoBlock||target.getBlock() instanceof io.github.tenol.microfab.chip.ChipBlock)
            return slot==Direction.DOWN.get3DDataValue()&&side.getAxis().isHorizontal();
        return true;
    }
    public static boolean vanillaSide(int slot,Direction side){
        Direction mount=Direction.from3DDataValue(slot);
        return side.getAxis()!=mount.getAxis()||side==mount;
    }
}
