package io.github.tenol.microfab.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.tenol.microfab.wiring.WireGeometry;
import io.github.tenol.microfab.wiring.WirePart;
import io.github.tenol.microfab.wiring.WiringEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;

public final class WireRenderer implements BlockEntityRenderer<WiringEntity> {
    private static final ResourceLocation[][] SPRITES=new ResourceLocation[16][2];
    private static final ResourceLocation[] BUS_SPRITES=new ResourceLocation[17];
    private static final ResourceLocation[] BARE_SPRITES=new ResourceLocation[2];
    static{
        for(int active=0;active<2;active++){
            String state=active==0?"off":"on";
            BARE_SPRITES[active]=ResourceLocation.fromNamespaceAndPath("microfab","block/bare_wire_"+state);
            for(DyeColor color:DyeColor.values()){
                SPRITES[color.getId()][active]=ResourceLocation.fromNamespaceAndPath("microfab","block/"+color.getName()+"_wire_"+state);
                if(active==0)BUS_SPRITES[color.getId()]=ResourceLocation.fromNamespaceAndPath("microfab","block/"+color.getName()+"_bus_off");
            }
            if(active==0)BUS_SPRITES[16]=ResourceLocation.fromNamespaceAndPath("microfab","block/universal_bus_off");
        }
    }
    public WireRenderer(BlockEntityRendererProvider.Context context){}
    @Override public AABB getRenderBoundingBox(WiringEntity entity){
        return new AABB(entity.getBlockPos()).inflate(4/16.0);
    }
    @Override public void render(WiringEntity entity,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer consumer=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for(int slot=0;slot<6;slot++){
            WirePart part=entity.part(slot);
            if(part==null)continue;
            TextureAtlasSprite sprite=atlas.apply(part.bus()?BUS_SPRITES[part.color()==null?16:part.color().getId()]
                    :part.bare()?BARE_SPRITES[part.power()>0?1:0]:SPRITES[part.color().getId()][part.power()>0?1:0]);
            Direction outward=Direction.from3DDataValue(slot).getOpposite();
            for(var piece:WireGeometry.pieces(slot,part,entity::part))
                cuboid(consumer,pose.last(),piece,sprite,outward,part.connections,part.bus(),part.bare(),light,overlay);
        }
    }
    private static void cuboid(VertexConsumer c,PoseStack.Pose p,WireGeometry.Piece piece,TextureAtlasSprite s,
                               Direction outward,int connections,boolean bus,boolean bare,int light,int overlay){
        AABB a=piece.box();
        float x=(float)a.minX,y=(float)a.minY,z=(float)a.minZ,X=(float)a.maxX,Y=(float)a.maxY,Z=(float)a.maxZ;
        if(X-x<.0001f||Y-y<.0001f||Z-z<.0001f)return;
        face(c,p,s,piece,outward,connections,bus,bare,Direction.DOWN,light,overlay,new float[]{x,y,z, X,y,z, X,y,Z, x,y,Z});
        face(c,p,s,piece,outward,connections,bus,bare,Direction.UP,light,overlay,new float[]{x,Y,Z, X,Y,Z, X,Y,z, x,Y,z});
        face(c,p,s,piece,outward,connections,bus,bare,Direction.NORTH,light,overlay,new float[]{X,y,z, x,y,z, x,Y,z, X,Y,z});
        face(c,p,s,piece,outward,connections,bus,bare,Direction.SOUTH,light,overlay,new float[]{x,y,Z, X,y,Z, X,Y,Z, x,Y,Z});
        face(c,p,s,piece,outward,connections,bus,bare,Direction.WEST,light,overlay,new float[]{x,y,z, x,y,Z, x,Y,Z, x,Y,z});
        face(c,p,s,piece,outward,connections,bus,bare,Direction.EAST,light,overlay,new float[]{X,y,Z, X,y,z, X,Y,z, X,Y,Z});
    }
    private static Direction.Axis otherAxis(Direction.Axis a,Direction.Axis b){
        for(Direction.Axis axis:Direction.Axis.values())if(axis!=a&&axis!=b)return axis;
        throw new IllegalArgumentException("Expected perpendicular axes");
    }
    private static float min(AABB box,Direction.Axis axis){
        return (float)switch(axis){case X->box.minX;case Y->box.minY;case Z->box.minZ;};
    }
    private static float max(AABB box,Direction.Axis axis){
        return (float)switch(axis){case X->box.maxX;case Y->box.maxY;case Z->box.maxZ;};
    }
    private static float local(float[] v,int i,Direction.Axis axis,AABB box){
        return (v[3*i+axis.ordinal()]-min(box,axis))*16;
    }
    private static float longitudinal(float[] v,int i,Direction.Axis axis,AABB box){
        // A corner crosses a cell boundary; use the corresponding two pixels
        // of the repeating strip in the next cell, not a rescaled strip.
        float origin=(float)Math.floor((min(box,axis)+max(box,axis))*.5);
        return (v[3*i+axis.ordinal()]-origin)*16;
    }
    private static float depth(float[] v,int i,Direction outward,AABB box){
        var axis=outward.getAxis();
        return outward.getAxisDirection()==Direction.AxisDirection.POSITIVE?
                (max(box,axis)-v[3*i+axis.ordinal()])*16:local(v,i,axis,box);
    }
    private static void face(VertexConsumer c,PoseStack.Pose pose,TextureAtlasSprite sprite,WireGeometry.Piece piece,
                             Direction outward,int connections,boolean bus,boolean bare,Direction face,int light,int overlay,float[] v){
        AABB box=piece.box(); Direction along=piece.direction();
        var normal=face.getAxis(); var mount=outward.getAxis();
        if(along==null&&normal!=mount&&(connections&(1<<face.get3DDataValue()))!=0)return;
        if(along!=null&&face==along.getOpposite())return; // central pad or preceding arm
        if(piece.innerTrimmed()&&face==along)return; // interface hidden by the owning corner arm
        if(piece.corner()&&face==outward.getOpposite())return; // second arm
        // A central pad on a straight wire is part of the same strip.
        // Use the junction texture only when the wire changes axis or branches.
        if(along==null){
            Direction straight=null;
            for(Direction d:Direction.values()){
                if(d.getAxis()==mount||(connections&(1<<d.get3DDataValue()))==0)continue;
                if(straight!=null&&straight.getAxis()!=d.getAxis()){straight=null;break;}
                straight=d;
            }
            along=straight;
        }
        if(bus&&along==null&&normal==mount){
            busJunction(c,pose,sprite,box,connections,face,light,overlay,v);
            return;
        }
        float widthPx=bus?6:bare?2:3,sideRow=widthPx,endRow=bus?10:bare?3:5,centerX=bus?8:4;
        for(int i=0;i<4;i++){
            float u,t;
            if(along==null){
                if(normal==mount){
                    var a=mount==Direction.Axis.X?Direction.Axis.Y:Direction.Axis.X;
                    var b=otherAxis(mount,a);
                    u=centerX+local(v,i,a,box);t=endRow+local(v,i,b,box); // junction pad
                }else {
                    var width=otherAxis(normal,mount);
                    // A bend or branch has exterior side walls, not extra cut ends.
                    if(connections!=0){u=longitudinal(v,i,width,box);t=sideRow+depth(v,i,outward,box);}
                    else {u=local(v,i,width,box);t=endRow+depth(v,i,outward,box);}
                }
            }else{
                var length=along.getAxis();
                var width=otherAxis(length,mount);
                float inset=(widthPx-(max(box,width)-min(box,width))*16)/2;
                if(piece.corner()&&face==along){
                    u=longitudinal(v,i,mount,box);t=inset+local(v,i,width,box); // second outward face of bend
                }else if(normal==mount){
                    u=longitudinal(v,i,length,box);t=inset+local(v,i,width,box); // top strip
                }else if(normal==length){
                    u=inset+local(v,i,width,box);t=endRow+depth(v,i,outward,box); // cut end
                }else{
                    u=longitudinal(v,i,length,box);t=sideRow+depth(v,i,outward,box); // side strip
                }
            }
            vertex(c,pose,sprite,face,light,overlay,v[3*i],v[3*i+1],v[3*i+2],u,t);
        }
    }
    private static boolean connected(int mask,Direction.Axis axis,boolean positive){
        for(Direction d:Direction.values())
            if(d.getAxis()==axis&&(d.getAxisDirection()==Direction.AxisDirection.POSITIVE)==positive)
                return (mask&(1<<d.get3DDataValue()))!=0;
        return false;
    }
    /** The 6x6 pad is nine 2x2 patches; erase only unused arms of the atlas cross. */
    private static void busJunction(VertexConsumer c,PoseStack.Pose pose,TextureAtlasSprite s,AABB box,
                                    int connections,Direction face,int light,int overlay,float[] v){
        var mount=face.getAxis();
        var a=mount==Direction.Axis.X?Direction.Axis.Y:Direction.Axis.X;
        var b=otherAxis(mount,a);
        for(int ia=0;ia<3;ia++)for(int ib=0;ib<3;ib++){
            boolean missingA=ia!=1&&ib==1&&!connected(connections,a,ia==2);
            boolean missingB=ib!=1&&ia==1&&!connected(connections,b,ib==2);
            for(int i=0;i<4;i++){
                float da=local(v,i,a,box)==0?0:2,db=local(v,i,b,box)==0?0:2;
                float u=8+ia*2+da,t=10+ib*2+db;
                // The two unmarked rows of the top strip provide an edge and
                // neutral interior for any side where there is no connection.
                if(missingA){u=6+db;t=ia==0?da:2-da;}
                if(missingB){u=6+da;t=ib==0?db:2-db;}
                float[] xyz={v[3*i],v[3*i+1],v[3*i+2]};
                xyz[a.ordinal()]=min(box,a)+(2*ia+da)/16;
                xyz[b.ordinal()]=min(box,b)+(2*ib+db)/16;
                vertex(c,pose,s,face,light,overlay,xyz[0],xyz[1],xyz[2],u,t);
            }
        }
    }
    private static void vertex(VertexConsumer c,PoseStack.Pose pose,TextureAtlasSprite sprite,Direction face,
                               int light,int overlay,float x,float y,float z,float u,float t){
        float atlasU=sprite.getU0()+(sprite.getU1()-sprite.getU0())*u/16;
        float atlasV=sprite.getV0()+(sprite.getV1()-sprite.getV0())*t/16;
        c.addVertex(pose,x,y,z).setColor(0xFFFFFFFF).setUv(atlasU,atlasV).setOverlay(overlay).setLight(light)
                .setNormal(pose,face.getStepX(),face.getStepY(),face.getStepZ());
    }
}
