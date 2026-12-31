package io.github.tenol.microfab;

import io.github.tenol.microfab.client.ReactorScreen;
import io.github.tenol.microfab.client.CrystalScreen;
import io.github.tenol.microfab.client.CrystalCoreRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import io.github.tenol.microfab.reactor.ReactorTankIntegration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.model.DynamicFluidContainerModel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = MicroFab.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MicroFabClient {
    @SubscribeEvent
    public static void registerExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_still");
            }
            @Override public ResourceLocation getFlowingTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_flow");
            }
            @Override public int getTintColor() { return 0xFFE2D46C; }
        }, MicroFab.CLEANING_REAGENT_TYPE.get());
    }

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(MicroFab.REACTOR_MENU.get(), ReactorScreen::new);
        event.register(MicroFab.CRYSTAL_MENU.get(), CrystalScreen::new);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(MicroFab.CRYSTAL_CORE_BE.get(), CrystalCoreRenderer::new);
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> state.hasProperty(ReactorTankIntegration.REACTOR)
                && state.getValue(ReactorTankIntegration.REACTOR) ? 0x777777 : 0xFFFFFF,
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_tank")));
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register(new DynamicFluidContainerModel.Colors(), MicroFab.CLEANING_REAGENT_BUCKET.get());
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemBlockRenderTypes.setRenderLayer(MicroFab.CLEANING_REAGENT.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(MicroFab.FLOWING_CLEANING_REAGENT.get(), RenderType.translucent());
        });
    }
}
