package io.github.tenol.microfab.wiring;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

public final class WireGeometry {
    private WireGeometry() {}
    /** The orientation of each cuboid is shared by the outline and texture renderer. */
    public record Piece(AABB box,Direction direction,boolean corner,boolean innerTrimmed){}
    public static List<AABB> boxes(int slot,WirePart wire) {
        return pieces(slot,wire).stream().map(Piece::box).toList();
    }
    public static List<AABB> boxes(int slot,WirePart wire,IntFunction<WirePart> neighbors) {
        return pieces(slot,wire,neighbors).stream().map(Piece::box).toList();
    }
    public static List<Piece> pieces(int slot,WirePart wire) {return pieces(slot,wire,i->null);}
    public static List<Piece> pieces(int slot,WirePart wire,IntFunction<WirePart> neighbors) {
        double w=wire.width(),h=wire.thickness();
        double[] center={.5,.5,.5},radius={w/2,w/2,w/2};
        Direction mount=Direction.from3DDataValue(slot);
        {
            int a=mount.getAxis().ordinal();
            center[a]=mount.getAxisDirection()==Direction.AxisDirection.NEGATIVE?h/2:1-h/2;
            radius[a]=h/2;
        }
        List<Piece> result=new ArrayList<>(9);
        result.add(new Piece(box(center,radius,null,0),null,false,false));
        for(Direction direction:Direction.values()) if((wire.connections&(1<<direction.get3DDataValue()))!=0) {
            boolean positive=direction.getAxisDirection()==Direction.AxisDirection.POSITIVE;
            double end=positive?1:0;
            int adjacentSlot=direction.get3DDataValue();
            WirePart other=neighbors.apply(adjacentSlot);
            // At an inner bend both arms would otherwise occupy the same volume.
            // The wider arm owns the bend; on equal sizes, the lower slot owns it.
            boolean trimmed=wire.connects(other)&&(other.connections&(1<<slot))!=0
                    &&(other.width()>w||(other.width()==w&&adjacentSlot<slot));
            if(trimmed)end=positive?1-other.thickness():other.thickness();
            result.add(new Piece(box(center,radius,direction,end),direction,false,trimmed));
        }
        // An external bend occupies the square between the two perpendicular
        // arms. Extend only the owner into the intervening cell by one thickness.
        for(Direction direction:Direction.values()){
            if(direction.getAxis()==mount.getAxis()||(wire.outerCorners&(1<<direction.get3DDataValue()))==0)continue;
            double[] cornerCenter=center.clone(),cornerRadius=radius.clone();
            int a=direction.getAxis().ordinal();
            boolean otherBus=(wire.cornerBuses&(1<<direction.get3DDataValue()))!=0;
            boolean otherBare=(wire.cornerBare&(1<<direction.get3DDataValue()))!=0;
            double otherH=(otherBus?4:otherBare?1:2)/16.0,otherW=(otherBus?6:otherBare?2:3)/16.0;
            cornerCenter[a]=direction.getAxisDirection()==Direction.AxisDirection.POSITIVE?1+otherH/2:-otherH/2;
            cornerRadius[a]=otherH/2;
            for(Direction.Axis axis:Direction.Axis.values())
                if(axis!=direction.getAxis()&&axis!=mount.getAxis())cornerRadius[axis.ordinal()]=Math.min(w,otherW)/2;
            result.add(new Piece(box(cornerCenter,cornerRadius,null,0),direction,true,false));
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
