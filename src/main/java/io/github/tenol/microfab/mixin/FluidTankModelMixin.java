package io.github.tenol.microfab.mixin;

import com.simibubi.create.content.fluids.tank.FluidTankModel;
import io.github.tenol.microfab.reactor.ReactorTankIntegration;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = FluidTankModel.class, remap = false)
public abstract class FluidTankModelMixin {
    @Inject(method = "getQuads", at = @At("RETURN"), cancellable = true)
    private void microfab$tint(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type,
            CallbackInfoReturnable<List<BakedQuad>> ci) {
        if (state == null || !state.hasProperty(ReactorTankIntegration.REACTOR) || !state.getValue(ReactorTankIntegration.REACTOR)) return;
        List<BakedQuad> result = new ArrayList<>(ci.getReturnValue().size());
        for (BakedQuad q : ci.getReturnValue()) {
            result.add(new BakedQuad(q.getVertices(), 0, q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion()));
        }
        ci.setReturnValue(result);
    }
}
