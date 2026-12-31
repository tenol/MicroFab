package io.github.tenol.microfab.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.compat.jei.category.animations.AnimatedBlazeBurner;
import com.simibubi.create.compat.jei.category.animations.AnimatedKinetics;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.reactor.Reaction;
import io.github.tenol.microfab.reactor.ReactorPanelBlock;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Client-only JEI previews using the actual Create and MicroFab block models. */
final class ProductionAnimations {
    private static final AnimatedBlazeBurner HEATER = new AnimatedBlazeBurner();
    private ProductionAnimations() {}

    private static BlockState create(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", name)).defaultBlockState();
    }
    private static BlockState tank() {
        return create("fluid_tank").setValue(FluidTankBlock.SHAPE, FluidTankBlock.Shape.PLAIN)
                .setValue(FluidTankBlock.TOP, true).setValue(FluidTankBlock.BOTTOM, true);
    }
    private static GuiGameElement.GuiRenderBuilder block(BlockState state, double scale, double x, double y, double z) {
        return new GuiGameElement.GuiBlockStateRenderBuilder(state)
                .lighting(AnimatedKinetics.DEFAULT_LIGHTING).atLocal(x,y,z).scale(scale);
    }
    private static void scene(PoseStack pose, float x, float y) {
        pose.translate(x,y,120);
        pose.mulPose(Axis.XP.rotationDegrees(-18));
        pose.mulPose(Axis.YP.rotationDegrees(27));
    }

    static void reactor(GuiGraphics g, Reaction recipe) {
        var pose = g.pose();
        AllGuiTextures.JEI_SHADOW.render(g, 58, 43);
        if (recipe.heated) {
            pose.pushPose();
            pose.translate(83, 15, 0);
            pose.scale(.73f, .73f, .73f);
            HEATER.withHeat(BlazeBurnerBlock.HeatLevel.KINDLED).draw(g, 0, 0);
            pose.popPose();
        }
        double size = recipe.heated ? 24 : 30;
        pose.pushPose();
        scene(pose, 83, recipe.heated ? 31 : 43);
        block(tank(),size,-.5,0,-.5).render(g);
        block(MicroFab.REACTOR_PANEL.get().defaultBlockState().setValue(ReactorPanelBlock.FACING,Direction.SOUTH),
                size,-.5,0,.5).render(g);
        pose.popPose();

        // A small moving fluid sample illustrates the timed feed into the opaque vessel.
        float t = AnimationTickHolder.getRenderTime();
        float phase = (t % 40f) / 40f;
        pose.pushPose();
        scene(pose, 36 + phase * 25, 30 + phase * 6);
        block(recipe.fluidInput().getFluid().defaultFluidState().createLegacyBlock(),11,-.5,0,-.5).render(g);
        pose.popPose();
        // The product emerges on the opposite side; use the actual recipe output.
        float outPhase = (phase + .5f) % 1f;
        if (outPhase > .18f) {
            if (!recipe.fluidOutput().isEmpty()) {
                pose.pushPose();
                scene(pose, 108 + outPhase*23, 30 + outPhase*6);
                block(recipe.fluidOutput().getFluid().defaultFluidState().createLegacyBlock(),11,-.5,0,-.5).render(g);
                pose.popPose();
            } else {
                pose.pushPose();
                pose.translate(105 + outPhase*26, 23 + outPhase*6, 125);
                pose.scale(.68f,.68f,.68f);
                g.renderItem(recipe.itemOutput(),0,0);
                pose.popPose();
            }
        }
    }

    static void crystal(GuiGraphics g) {
        var pose = g.pose();
        AllGuiTextures.JEI_SHADOW.render(g, 58, 57);
        // A compact cutaway renders the central tank, access panel and working gearbox train.
        pose.pushPose();
        pose.translate(83,38,0);
        pose.scale(.57f,.57f,.57f);
        HEATER.withHeat(BlazeBurnerBlock.HeatLevel.SEETHING).draw(g,0,0);
        pose.popPose();
        pose.pushPose();
        scene(pose,83,44);
        final double s = 13;
        BlockState iron = create("industrial_iron_block");
        BlockState gearbox = create("gearbox").setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        BlockState shaft = create("shaft").setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        for (int x = -1; x <= 1; x++) block(iron,s,x-.5,1,-.5).render(g);
        block(tank(),s,-.5,0,-.5).render(g);
        block(MicroFab.CRYSTAL_CORE.get().defaultBlockState(),s,-.5,-1,-.5).render(g);
        block(gearbox,s,-1.5,-1,-.5).render(g);
        block(gearbox,s,.5,-1,-.5).render(g);
        float angle = AnimatedKinetics.getCurrentAngle()*3;
        for (int x : new int[]{-2,-1,1,2}) {
            block(shaft,s,x-.5,-1,-.5).rotateBlock(angle,0,0).render(g);
        }
        block(MicroFab.CRYSTAL_PANEL.get().defaultBlockState(),s,-.5,-1,.5).render(g);
        for (int x = -1; x <= 1; x++) block(iron,s,x-.5,-2,-.5).render(g);
        pose.popPose();
    }
}
