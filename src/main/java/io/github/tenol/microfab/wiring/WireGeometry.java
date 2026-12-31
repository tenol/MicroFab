package io.github.tenol.microfab.wiring;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;

public final class WireGeometry {
    private WireGeometry() {}
    public static List<AABB> boxes(int slot,WirePart wire) {
        double w=wire.width(),h=wire.thickness();
        double[] center={.5,.5,.5},radius={w/2,w/2,w/2};
        Direction mount=Direction.from3DDataValue(slot);
        {
            int a=mount.getAxis().ordinal();
            center[a]=mount.getAxisDirection()==Direction.AxisDirection.NEGATIVE?h/2:1-h/2;
            radius[a]=h/2;
        }
        List<AABB> result=new ArrayList<>(9);
        result.add(box(center,radius,null,0));
        for(Direction direction:Direction.values()) if((wire.connections&(1<<direction.get3DDataValue()))!=0) {
            double end=direction.getAxisDirection()==Direction.AxisDirection.POSITIVE?1:0;
            result.add(box(center,radius,direction,end));
        }
        // An external bend occupies the square between the two perpendicular
        // arms. Extend only the owner into the intervening cell by one thickness.
        for(Direction direction:Direction.values()){
            if(direction.getAxis()==mount.getAxis()||(wire.outerCorners&(1<<direction.get3DDataValue()))==0)continue;
            double[] cornerCenter=center.clone(),cornerRadius=radius.clone();
            int a=direction.getAxis().ordinal();
            cornerCenter[a]=direction.getAxisDirection()==Direction.AxisDirection.POSITIVE?1+h/2:-h/2;
            cornerRadius[a]=h/2;
            result.add(box(cornerCenter,cornerRadius,null,0));
        }
        return result;
    }
    private static AABB box(double[] center,double[] radius,Direction direction,double end) {
        double[] lo={center[0]-radius[0],center[1]-radius[1],center[2]-radius[2]};
        double[] hi={center[0]+radius[0],center[1]+radius[1],center[2]+radius[2]};
        if(direction!=null) {
            int a=direction.getAxis().ordinal();
            // The branch begins at the edge of the central pad rather than overlapping it.
            if(direction.getAxisDirection()==Direction.AxisDirection.POSITIVE) {lo[a]=hi[a];hi[a]=Math.max(lo[a],end);}
            else {hi[a]=lo[a];lo[a]=Math.min(hi[a],end);}
        }
        return new AABB(lo[0],lo[1],lo[2],hi[0],hi[1],hi[2]);
    }
}
