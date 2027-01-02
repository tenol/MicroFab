package io.github.tenol.microfab.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.tenol.microfab.czochralski.CrystalCoreEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Render the two crosswise axles directly; the kinetic shaft block itself is not a normal static model. */
public final class CrystalCoreRenderer implements BlockEntityRenderer<CrystalCoreEntity> {
    private static final ResourceLocation SIDE=ResourceLocation.fromNamespaceAndPath("create","block/axis");
    private static final ResourceLocation END=ResourceLocation.fromNamespaceAndPath("create","block/axis_top");
    public CrystalCoreRenderer(BlockEntityRendererProvider.Context context){}
    @Override public void render(CrystalCoreEntity be,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        if(be.getLevel()==null)return;
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer c=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        float angle=(float)(((be.getLevel().getGameTime()+partial)*be.getSpeed()*.3)%360);
        for(int i=0;i<2;i++){
            pose.pushPose();pose.translate(.5,.5,.5);
            if(i==1)pose.mulPose(Axis.YP.rotationDegrees(90));
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
            axle(c,pose.last(),atlas.apply(SIDE),atlas.apply(END),light,overlay);
            pose.popPose();
        }
    }
    private static void axle(VertexConsumer c,PoseStack.Pose p,TextureAtlasSprite s,TextureAtlasSprite e,int light,int overlay){
        float a=-.125f,b=.125f,z=-.5005f,Z=.5005f;
        face(c,p,e,Direction.NORTH,light,overlay,new float[]{b,a,z,a,a,z,a,b,z,b,b,z},6,6,10,10);
        face(c,p,e,Direction.SOUTH,light,overlay,new float[]{a,a,Z,b,a,Z,b,b,Z,a,b,Z},6,6,10,10);
        face(c,p,s,Direction.WEST,light,overlay,new float[]{a,a,z,a,a,Z,a,b,Z,a,b,z},6,0,10,16);
        face(c,p,s,Direction.EAST,light,overlay,new float[]{b,a,Z,b,a,z,b,b,z,b,b,Z},6,0,10,16);
        face(c,p,s,Direction.DOWN,light,overlay,new float[]{a,a,z,b,a,z,b,a,Z,a,a,Z},6,0,10,16);
        face(c,p,s,Direction.UP,light,overlay,new float[]{a,b,Z,b,b,Z,b,b,z,a,b,z},6,0,10,16);
    }
    private static void face(VertexConsumer c,PoseStack.Pose p,TextureAtlasSprite sprite,Direction face,int light,int overlay,float[] v,float u0,float v0,float u1,float v1){
        float[] uv={u0,v1,u1,v1,u1,v0,u0,v0};
        for(int i=0;i<4;i++){
            float u=sprite.getU0()+(sprite.getU1()-sprite.getU0())*uv[2*i]/16;
            float t=sprite.getV0()+(sprite.getV1()-sprite.getV0())*uv[2*i+1]/16;
            c.addVertex(p,v[3*i],v[3*i+1],v[3*i+2]).setColor(0xFFFFFFFF).setUv(u,t).setOverlay(overlay).setLight(light)
                    .setNormal(p,face.getStepX(),face.getStepY(),face.getStepZ());
        }
    }
}
