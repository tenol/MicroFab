package io.github.tenol.microfab.reactor;

import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import javax.annotation.Nullable;

public final class ReactorTankIntegration {
    public static final BooleanProperty REACTOR = BooleanProperty.create("microfab_reactor");
    private ReactorTankIntegration() {}

    @Nullable public static ReactorPanelBlockEntity panelFor(FluidTankBlockEntity part) {
        Level level = part.getLevel();
        if (level == null || !level.hasChunkAt(part.getController())) return null;
        FluidTankBlockEntity tank = part.getControllerBE();
        if (tank == null || tank.boiler.isActive()) return null;
        BlockPos pos = ReactorPanelBlockEntity.findPanel(level, tank);
        return pos != null && level.getBlockEntity(pos) instanceof ReactorPanelBlockEntity panel && !panel.isRemoved() && !panel.isDetached() ? panel : null;
    }

    // Registered before Create's original fluid handler, so its native handler remains the fallback.
    @SuppressWarnings("unchecked")
    public static void registerTankPorts(RegisterCapabilitiesEvent event) {
        BlockEntityType<FluidTankBlockEntity> type = (BlockEntityType<FluidTankBlockEntity>) (BlockEntityType<?>)
                BuiltInRegistries.BLOCK_ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_tank"));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type, (part, side) -> {
            ReactorPanelBlockEntity panel = panelFor(part);
            return panel == null ? null : panel.tankFluidPort();
        });
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (part, side) -> {
            ReactorPanelBlockEntity panel = panelFor(part);
            return panel == null ? null : panel.tankItemPort();
        });
    }

    public static void applyAppearance(FluidTankBlockEntity tank, boolean active, boolean restoreWindows, boolean invalidate) {
        Level level = tank.getLevel();
        if (level == null || level.isClientSide) return;
        if (active && Boolean.TRUE.equals(tank.getExtraData())) {
            tank.setWindows(false);
            tank.setChanged();
        } else if (!active && restoreWindows && !tank.boiler.isActive()) {
            tank.setWindows(true);
            tank.setChanged();
        }
        BlockPos base = tank.getBlockPos();
        for (int y = 0; y < tank.getHeight(); y++) for (int x = 0; x < tank.getWidth(); x++) for (int z = 0; z < tank.getWidth(); z++) {
            BlockPos p = base.offset(x,y,z);
            if (!level.hasChunkAt(p)) continue;
            BlockState s = level.getBlockState(p);
            if (!s.hasProperty(REACTOR)) continue;
            BlockState next = s.setValue(REACTOR, active);
            if (active) next = next.setValue(FluidTankBlock.SHAPE, FluidTankBlock.Shape.PLAIN);
            if (next != s) {
                level.setBlock(p, next, 2);
                level.getChunkSource().getLightEngine().checkBlock(p);
            }
            if (invalidate || next != s) level.invalidateCapabilities(p);
        }
    }

    public static void clearOrphanedAppearance(FluidTankBlockEntity tank) {
        Level level = tank.getLevel();
        if (level == null || level.isClientSide || !tank.isController()) return;
        if (level.getGameTime() % 10 == 0 && tank.getBlockState().hasProperty(REACTOR)
                && tank.getBlockState().getValue(REACTOR) && panelFor(tank) == null)
            applyAppearance(tank, false, !tank.boiler.isActive(), true);
    }
}
