package io.github.tenol.microfab.verification;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.reactor.ReactorPanelBlockEntity;
import io.github.tenol.microfab.reactor.ReactorPanelBlock;
import io.github.tenol.microfab.reactor.ReactorMenu;
import io.github.tenol.microfab.reactor.Reaction;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.kinetics.fan.processing.SplashingRecipe;
import io.github.tenol.microfab.reactor.ReactorTankIntegration;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import net.minecraft.world.level.block.Blocks;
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
            var inv = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(tank), Direction.UP);
            var input = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(tank), Direction.WEST);
            helper.assertTrue(inv != null && input != null, "Missing capability");
            helper.assertTrue(inv.insertItem(0, new ItemStack(Items.QUARTZ), false).isEmpty(), "Quartz rejected");
            helper.assertTrue(inv.insertItem(1, new ItemStack(Items.REDSTONE), false).isEmpty(), "Redstone rejected");
            helper.assertTrue(input.fill(new FluidStack(Fluids.WATER, 250), IFluidHandler.FluidAction.EXECUTE) == 250, "Water rejected");
        });
        helper.runAfterDelay(135, () -> {
            var output = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(tank), Direction.DOWN);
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
            var inv = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(tank.above()), Direction.UP);
            helper.assertTrue(inv != null && inv.getSlots() == 6, "Item capacity did not scale with tank volume");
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
            ItemStack result = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(tank.above()), Direction.NORTH).extractItem(4, 3, false);
            helper.assertTrue(result.is(MicroFab.POLYCRYSTALLINE_SILICON.get()) && result.getCount() == 3, "Heated volume-2 reaction did not produce 3 silicon");
            helper.succeed();
        });
    }

    @GameTest(template = "reactor_test", timeoutTicks = 100)
    public static void portsAndBuckets(GameTestHelper h) {
        BlockPos tank = new BlockPos(2, 1, 2), panel = tank.relative(Direction.EAST);
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_tank"));
        h.setBlock(tank, block);
        h.assertTrue(!h.getLevel().getBlockState(h.absolutePos(tank)).getValue(ReactorTankIntegration.REACTOR), "Ordinary tank starts converted");
        h.setBlock(tank.above(), block);
        h.setBlock(panel, MicroFab.REACTOR_PANEL.get().defaultBlockState().setValue(ReactorPanelBlock.FACING, Direction.EAST));
        h.runAfterDelay(20, () -> {
            var level = h.getLevel();
            var state = level.getBlockState(h.absolutePos(tank));
            h.assertTrue(state.getValue(ReactorTankIntegration.REACTOR) && state.getValue(FluidTankBlock.SHAPE) == FluidTankBlock.Shape.PLAIN, "Tank appearance not changed");
            h.assertTrue(level.getBlockState(h.absolutePos(tank.above())).getValue(ReactorTankIntegration.REACTOR), "Upper tank not converted");
            for (Direction side : Direction.values()) {
                h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(tank), side) != null, "Missing item port " + side);
                h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(tank.above()), side) != null, "Missing fluid port " + side);
            }
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var center = h.absolutePos(panel).getCenter();
            player.setPos(center.x, center.y, center.z);
            ReactorPanelBlockEntity access = h.getBlockEntity(panel);
            var menu = new ReactorMenu(1, player.getInventory(), access);
            menu.setCarried(new ItemStack(Items.WATER_BUCKET));
            h.assertTrue(menu.clickMenuButton(player, ReactorMenu.INPUT_BUCKET), "GUI fill rejected");
            h.assertTrue(menu.getCarried().is(Items.BUCKET) && menu.fluidAmount(0) == 1000, "GUI bucket did not fill 1000 mB");
            var fluid = level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(tank.above()), Direction.NORTH);
            h.assertTrue(fluid.drain(1000, IFluidHandler.FluidAction.SIMULATE).isEmpty(), "Automation drained input");
            h.assertTrue(fluid.fill(new FluidStack(MicroFab.CLEANING_REAGENT.get(), 1000), IFluidHandler.FluidAction.SIMULATE) == 0, "Mixed fluids");
            h.assertTrue(menu.clickMenuButton(player, ReactorMenu.INPUT_BUCKET) && menu.getCarried().is(Items.WATER_BUCKET), "GUI could not drain input");
            h.assertTrue(menu.fluidAmount(0) == 0, "Input not empty");
            menu.setCarried(new ItemStack(MicroFab.CLEANING_REAGENT_BUCKET.get()));
            h.assertTrue(menu.clickMenuButton(player, ReactorMenu.OUTPUT_BUCKET), "GUI product fill rejected");
            h.assertTrue(menu.getCarried().is(Items.BUCKET), "Expected normal empty bucket");
            var drained = fluid.drain(1000, IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(drained.getAmount() == 1000 && drained.getFluid() == MicroFab.CLEANING_REAGENT.get(), "Output port failed");
            var item = level.getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(tank), Direction.WEST);
            h.assertTrue(item.insertItem(0, new ItemStack(Items.COBBLESTONE), false).isEmpty(), "Arbitrary input rejected");
            h.assertTrue(item.extractItem(0, 1, true).isEmpty(), "Automation extracted input");
            h.assertTrue(menu.slots.get(0).getItem().is(Items.COBBLESTONE), "GUI not linked to input");
            menu.slots.get(9).set(new ItemStack(Items.DIAMOND));
            h.assertTrue(item.extractItem(4, 1, false).is(Items.DIAMOND), "GUI output not linked");
            h.setBlock(panel, Blocks.AIR);
        });
        h.runAfterDelay(35, () -> {
            var level = h.getLevel();
            h.assertTrue(!level.getBlockState(h.absolutePos(tank)).getValue(ReactorTankIntegration.REACTOR), "Tank did not revert");
            h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(tank), Direction.WEST) == null, "Item port remained after detach");
            // Vanilla LiquidBlock pickup and BucketItem emptyContents round-trip.
            BlockPos fluidPos = h.absolutePos(new BlockPos(1, 2, 1));
            level.setBlockAndUpdate(fluidPos, MicroFab.CLEANING_REAGENT_BLOCK.get().defaultBlockState());
            ItemStack bucket = MicroFab.CLEANING_REAGENT_BLOCK.get().pickupBlock(null, level, fluidPos, level.getBlockState(fluidPos));
            h.assertTrue(bucket.is(MicroFab.CLEANING_REAGENT_BUCKET.get()), "Vanilla source pickup failed");
            h.assertTrue(MicroFab.CLEANING_REAGENT_BUCKET.get().emptyContents(null, level, fluidPos, null, bucket), "Vanilla bucket pour failed");
            h.assertTrue(level.getFluidState(fluidPos).getType() == MicroFab.CLEANING_REAGENT.get(), "Poured fluid incorrect");
            h.succeed();
        });
    }
    @GameTest(template = "reactor_test", timeoutTicks = 300)
    public static void waferProduction(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        var cutting = manager.byKey(ResourceLocation.fromNamespaceAndPath("microfab","cutting/raw_silicon_wafer")).orElseThrow().value();
        h.assertTrue(cutting instanceof CuttingRecipe, "Wafer cutting recipe not loaded");
        var cut = (CuttingRecipe) cutting;
        h.assertTrue(cut.getIngredients().get(0).test(new ItemStack(MicroFab.MONOCRYSTALLINE_INGOT.get())), "Incorrect cutting input");
        var cutResults = cut.rollResults();
        h.assertTrue(cutResults.size()==1 && cutResults.getFirst().is(MicroFab.RAW_SILICON_WAFER.get()) && cutResults.getFirst().getCount()==16, "Cutting must yield 16 raw wafers");
        var splashing = manager.byKey(ResourceLocation.fromNamespaceAndPath("microfab","splashing/silicon_wafer")).orElseThrow().value();
        h.assertTrue(splashing instanceof SplashingRecipe, "Wafer splashing recipe not loaded");
        var wash = (SplashingRecipe) splashing;
        h.assertTrue(wash.getIngredients().get(0).test(new ItemStack(MicroFab.CLEANED_SILICON_WAFER.get())), "Incorrect washing input");
        var washed = wash.rollResults();
        h.assertTrue(washed.size()==1 && washed.getFirst().is(MicroFab.SILICON_WAFER.get()) && washed.getFirst().getCount()==1, "Washing must yield one wafer");
        var tank = new BlockPos(2, 1, 2);
        var panel = tank.relative(Direction.EAST);
        h.setBlock(tank,BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create","fluid_tank")));
        h.setBlock(panel, MicroFab.REACTOR_PANEL.get().defaultBlockState().setValue(ReactorPanelBlock.FACING,Direction.EAST));
        h.runAfterDelay(15, () -> {
            ReactorPanelBlockEntity access = h.getBlockEntity(panel);
            access.selectReaction(Reaction.CLEANED_SILICON_WAFER);
            h.assertTrue(access.tankItemPort().insertItem(0,new ItemStack(MicroFab.RAW_SILICON_WAFER.get(),3),false).isEmpty(),"Raw wafers rejected");
            h.assertTrue(access.tankFluidPort().fill(new FluidStack(MicroFab.CLEANING_REAGENT.get(),500), IFluidHandler.FluidAction.EXECUTE)==500,"Cleaning reagent rejected");
        });
        h.runAfterDelay(270, () -> {
            ReactorPanelBlockEntity access = h.getBlockEntity(panel);
            var results = access.tankItemPort().extractItem(2,3,false);
            h.assertTrue(results.is(MicroFab.CLEANED_SILICON_WAFER.get()) && results.getCount()==2,"Exactly two cleaned wafers expected from 500 mB");
            h.assertTrue(access.guiInputs().getStackInSlot(0).getCount()==1,"Excess raw wafer consumed");
            h.assertTrue(access.guiTank(0).isEmpty(),"Reagent not exhausted");
            h.succeed();
        });
    }

}
