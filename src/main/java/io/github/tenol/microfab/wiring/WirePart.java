package io.github.tenol.microfab.wiring;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** One surface-mounted, analogue redstone conductor. */
public final class WirePart {
    private int power;
    public int connections;
    /** Exterior bends rendered by this part only (one owner per bend). */
    public int outerCorners;
    public int power(){return power;}
    public boolean setPower(int level){
        int next=Math.max(0,Math.min(15,level));
        if(power==next)return false;
        power=next;
        return true;
    }
    public ItemStack stack(){return new ItemStack(WireRegistry.WHITE_WIRE.get());}
    public double width(){return 3/16.0;}
    public double thickness(){return 2/16.0;}
    public static boolean vanillaSide(int slot,Direction side){
        Direction mount=Direction.from3DDataValue(slot);
        return side.getAxis()!=mount.getAxis()||side==mount;
    }
}
