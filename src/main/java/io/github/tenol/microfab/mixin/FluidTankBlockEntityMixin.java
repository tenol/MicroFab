package io.github.tenol.microfab.mixin;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import io.github.tenol.microfab.reactor.ReactorTankIntegration;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FluidTankBlockEntity.class, remap = false)
public abstract class FluidTankBlockEntityMixin {
    @Inject(method = "registerCapabilities", at = @At("HEAD"))
    private static void microfab$registerPorts(RegisterCapabilitiesEvent event, CallbackInfo ci) {
        ReactorTankIntegration.registerTankPorts(event);
    }
    @Inject(method = "tick", at = @At("TAIL"))
    private void microfab$clearOrphan(CallbackInfo ci) {
        ReactorTankIntegration.clearOrphanedAppearance((FluidTankBlockEntity) (Object) this);
    }
    @Inject(method = "toggleWindows", at = @At("HEAD"), cancellable = true)
    private void microfab$keepClosed(CallbackInfo ci) {
        if (ReactorTankIntegration.panelFor((FluidTankBlockEntity) (Object) this) != null) ci.cancel();
    }
}
