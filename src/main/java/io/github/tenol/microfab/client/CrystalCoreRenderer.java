package io.github.tenol.microfab.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.tenol.microfab.czochralski.CrystalCoreEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class CrystalCoreRenderer implements BlockEntityRenderer<CrystalCoreEntity> {
    private final BlockRenderDispatcher dispatcher;
    public CrystalCoreRenderer(BlockEntityRendererProvider.Context context) { dispatcher = context.getBlockRenderDispatcher(); }
    @Override public void render(CrystalCoreEntity be, float partialTick, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        if (be.getLevel() == null) return;
        var shaft = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create","shaft")).defaultBlockState();
        float angle = (float)(((be.getLevel().getGameTime()+partialTick)*be.getSpeed()*.3)%360);
        for (Direction.Axis axis : new Direction.Axis[]{Direction.Axis.X,Direction.Axis.Z}) {
            pose.pushPose();
            pose.translate(.5,.5,.5);
            pose.mulPose((axis == Direction.Axis.X ? Axis.XP : Axis.ZP).rotationDegrees(angle));
            pose.translate(-.5,-.5,-.5);
            dispatcher.renderSingleBlock(shaft.setValue(BlockStateProperties.AXIS,axis),pose,buffer,light,overlay);
            pose.popPose();
        }
    }
}
