package io.github.tenol.microfab.verification;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.reactor.ReactorPanelBlockEntity;
import io.github.tenol.microfab.reactor.ReactorPanelBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class ReactorSmokeTest {
    @GameTest(template = "reactor_test", timeoutTicks = 230)
    public static void reagent(GameTestHelper helper) {
        BlockPos tank = new BlockPos(2, 1, 2);
        BlockPos panel = tank.relative(Direction.EAST);
        helper.setBlock(tank, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_tank")));
        helper.setBlock(panel, MicroFab.REACTOR_PANEL.get().defaultBlockState().setValue(ReactorPanelBlock.FACING, Direction.EAST));
        helper.runAfterDelay(15, () -> {
            var inv = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(panel), Direction.EAST);
            var input = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(tank), Direction.WEST);
            helper.assertTrue(inv != null && input != null, "Missing capability");
            helper.assertTrue(inv.insertItem(0, new ItemStack(Items.QUARTZ), false).isEmpty(), "Quartz rejected");
            helper.assertTrue(inv.insertItem(1, new ItemStack(Items.REDSTONE), false).isEmpty(), "Redstone rejected");
            helper.assertTrue(input.fill(new FluidStack(Fluids.WATER, 250), IFluidHandler.FluidAction.EXECUTE) == 250, "Water rejected");
        });
        helper.runAfterDelay(135, () -> {
            var output = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(panel), Direction.EAST);
            var result = output.drain(250, IFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(result.getAmount() == 250 && result.getFluid() == MicroFab.CLEANING_REAGENT.get(), "Cleaning reagent not produced");
            helper.succeed();
        });
    }

    @GameTest(template = "reactor_test", timeoutTicks = 300)
    public static void heatedMultiblock(GameTestHelper helper) {
        BlockPos tank = new BlockPos(2, 1, 2);
        BlockPos panel = tank.relative(Direction.EAST);
        var tankBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_tank"));
        helper.setBlock(tank, tankBlock);
        helper.setBlock(tank.above(), tankBlock);
        helper.setBlock(panel, MicroFab.REACTOR_PANEL.get().defaultBlockState().setValue(ReactorPanelBlock.FACING, Direction.EAST));
        helper.runAfterDelay(20, () -> {
            FluidTankBlockEntity part = helper.getBlockEntity(tank);
            helper.assertTrue(part.getControllerBE().getTotalTankSize() == 2, "Two tanks did not merge");
            ReactorPanelBlockEntity access = helper.getBlockEntity(panel);
            access.selectNext(helper.makeMockPlayer(GameType.SURVIVAL));
            var inv = access.itemPort(Direction.EAST);
            helper.assertTrue(inv.getSlots() == 6, "Item capacity did not scale with tank volume");
            helper.assertTrue(inv.insertItem(0, new ItemStack(MicroFab.TECHNICAL_SILICON.get(), 4), false).isEmpty(), "Silicon rejected");
            var input = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(tank), Direction.WEST);
            helper.assertTrue(input.fill(new FluidStack(MicroFab.CLEANING_REAGENT.get(), 250), IFluidHandler.FluidAction.EXECUTE) == 250, "Reagent rejected");
        });
        helper.runAfterDelay(115, () -> {
            // Longer than the 80-tick processing time at volume 2, but without heat.
            ReactorPanelBlockEntity access = helper.getBlockEntity(panel);
            var inv = access.itemPort(Direction.EAST);
            helper.assertTrue(inv.extractItem(4, 3, true).isEmpty(), "Reaction ran without heat");
            BlockPos burnerPos = tank.below();
            var burner = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "blaze_burner"));
            helper.setBlock(burnerPos, burner.defaultBlockState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED));
            BlazeBurnerBlockEntity be = helper.getBlockEntity(burnerPos);
            var nbt = be.saveWithoutMetadata(helper.getLevel().registryAccess());
            nbt.putInt("fuelLevel", 1);
            nbt.putInt("burnTimeRemaining", 1200);
            be.loadWithComponents(nbt, helper.getLevel().registryAccess());
            be.updateBlockState();
        });
        helper.runAfterDelay(215, () -> {
            ReactorPanelBlockEntity access = helper.getBlockEntity(panel);
            ItemStack result = access.itemPort(Direction.EAST).extractItem(4, 3, false);
            helper.assertTrue(result.is(MicroFab.POLYCRYSTALLINE_SILICON.get()) && result.getCount() == 3, "Heated volume-2 reaction did not produce 3 silicon");
            helper.succeed();
        });
    }
}
