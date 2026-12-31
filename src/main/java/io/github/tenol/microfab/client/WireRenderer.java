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
import net.minecraft.world.phys.AABB;

public final class WireRenderer implements BlockEntityRenderer<WiringEntity> {
    private static final ResourceLocation SURFACE=ResourceLocation.fromNamespaceAndPath("microfab","block/white_wire");
    public WireRenderer(BlockEntityRendererProvider.Context context){}
    @Override public AABB getRenderBoundingBox(WiringEntity entity){
        return new AABB(entity.getBlockPos()).inflate(2/16.0);
    }
    @Override public void render(WiringEntity entity,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer consumer=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for(int slot=0;slot<6;slot++){
            WirePart part=entity.part(slot);
            if(part==null)continue;
            TextureAtlasSprite sprite=atlas.apply(SURFACE);
            Direction outward=Direction.from3DDataValue(slot).getOpposite();
            for(AABB box:WireGeometry.boxes(slot,part))
                cuboid(consumer,pose.last(),box,sprite,outward,part.power()>0,light,overlay);
        }
    }
    private static void cuboid(VertexConsumer c,PoseStack.Pose p,AABB a,TextureAtlasSprite s,Direction outward,boolean powered,int light,int overlay){
        float x=(float)a.minX,y=(float)a.minY,z=(float)a.minZ,X=(float)a.maxX,Y=(float)a.maxY,Z=(float)a.maxZ;
        if(X-x<.0001f||Y-y<.0001f||Z-z<.0001f)return;
        // Solid white-grey material; no wire contacts, colors or complex UV atlas.
        face(c,p,s,shade(powered,outward,Direction.DOWN),light,overlay,0,-1,0,new float[]{x,y,z, X,y,z, X,y,Z, x,y,Z});
        face(c,p,s,shade(powered,outward,Direction.UP),light,overlay,0,1,0,new float[]{x,Y,Z, X,Y,Z, X,Y,z, x,Y,z});
        face(c,p,s,shade(powered,outward,Direction.NORTH),light,overlay,0,0,-1,new float[]{X,y,z, x,y,z, x,Y,z, X,Y,z});
        face(c,p,s,shade(powered,outward,Direction.SOUTH),light,overlay,0,0,1,new float[]{x,y,Z, X,y,Z, X,Y,Z, x,Y,Z});
        face(c,p,s,shade(powered,outward,Direction.WEST),light,overlay,-1,0,0,new float[]{x,y,z, x,y,Z, x,Y,Z, x,Y,z});
        face(c,p,s,shade(powered,outward,Direction.EAST),light,overlay,1,0,0,new float[]{X,y,Z, X,y,z, X,Y,z, X,Y,Z});
    }
    private static int shade(boolean powered,Direction outward,Direction face){
        int value=face==outward? (powered?220:158): face==outward.getOpposite()? (powered?153:108): (powered?184:132);
        return 0xFF000000|(value<<16)|(value<<8)|value;
    }
    private static void face(VertexConsumer c,PoseStack.Pose pose,TextureAtlasSprite sprite,int color,int light,int overlay,
                             float nx,float ny,float nz,float[] v){
        float[] u={sprite.getU0(),sprite.getU1(),sprite.getU1(),sprite.getU0()};
        float[] t={sprite.getV1(),sprite.getV1(),sprite.getV0(),sprite.getV0()};
        for(int i=0;i<4;i++)c.addVertex(pose,v[3*i],v[3*i+1],v[3*i+2]).setColor(color)
                .setUv(u[i],t[i]).setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);
    }
}
