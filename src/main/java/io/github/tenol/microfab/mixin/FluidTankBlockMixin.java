package io.github.tenol.microfab.mixin;

import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import io.github.tenol.microfab.reactor.ReactorPanelBlockEntity;
import io.github.tenol.microfab.reactor.ReactorTankIntegration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FluidTankBlock.class, remap = false)
public abstract class FluidTankBlockMixin extends Block {
    protected FluidTankBlockMixin(Properties properties) { super(properties); }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void microfab$defaultReactor(Properties properties, boolean creative, CallbackInfo ci) {
        registerDefaultState(defaultBlockState().setValue(ReactorTankIntegration.REACTOR, false));
    }

    @Inject(method = "createBlockStateDefinition", at = @At("TAIL"))
    private void microfab$reactorState(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        builder.add(ReactorTankIntegration.REACTOR);
    }
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void microfab$bucketPort(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<ItemInteractionResult> ci) {
        if (!state.getValue(ReactorTankIntegration.REACTOR) || FluidUtil.getFluidHandler(stack).isEmpty()) return;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FluidTankBlockEntity part) {
            ReactorPanelBlockEntity panel = ReactorTankIntegration.panelFor(part);
            if (panel != null) FluidUtil.interactWithFluidHandler(player, hand, panel.tankFluidPort());
        }
        ci.setReturnValue(ItemInteractionResult.sidedSuccess(level.isClientSide));
    }
}
