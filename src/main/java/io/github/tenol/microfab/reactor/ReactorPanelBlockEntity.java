package io.github.tenol.microfab.reactor;

import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import javax.annotation.Nullable;

public final class ReactorPanelBlockEntity extends BlockEntity {
    private Reaction reaction = Reaction.CLEANING_REAGENT;
    private int progress;
    private int volume = 1;
    private int inputSlots = 2;
    private int outputSlots = 1;
    private boolean operational;
    private boolean detaching;
    private boolean hasPreviousWindows;
    private boolean previousWindows;
    private BlockPos lastController;
    private final Storage inputs = new Storage(2);
    private final Storage outputs = new Storage(1);
    // Create's controller tank holds the reactant. The panel has a separate product tank
    // so input water and output reagent never overwrite one another.
    private final FluidTank product = new FluidTank(1000) {
        @Override protected void onContentsChanged() { setChanged(); }
    };

    private final IItemHandler items = new IItemHandler() {
        @Override public int getSlots() { return inputs.getSlots() + outputs.getSlots(); }
        @Override public ItemStack getStackInSlot(int slot) {
            if (slot < 0 || slot >= getSlots()) return ItemStack.EMPTY;
            return slot < inputs.getSlots() ? inputs.getStackInSlot(slot) : outputs.getStackInSlot(slot - inputs.getSlots());
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot < 0 || slot >= inputSlots || !operational) return stack;
            return inputs.insertItem(slot, stack, simulate);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            // Funnels can only take the finished product, not the reactants.
            int index = slot - inputs.getSlots();
            return index < 0 || index >= outputs.getSlots() ? ItemStack.EMPTY : outputs.extractItem(index, amount, simulate);
        }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot >= 0 && slot < inputSlots;
        }
    };

    private final IFluidHandler fluids = new IFluidHandler() {
        @Override public int getTanks() { return 2; }
        @Override public FluidStack getFluidInTank(int tank) {
            FluidTank in = inputTank();
            return tank == 0 ? (in == null ? FluidStack.EMPTY : in.getFluid().copy()) :
                    tank == 1 ? product.getFluid().copy() : FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) {
            FluidTank in = inputTank();
            return tank == 0 ? (in == null ? 0 : in.getCapacity()) : tank == 1 ? product.getCapacity() : 0;
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            FluidTank in = inputTank();
            return tank == 0 && in != null && in.isFluidValid(stack) && (in.isEmpty() || FluidStack.isSameFluidSameComponents(in.getFluid(), stack));
        }
        @Override public int fill(FluidStack resource, FluidAction action) {
            FluidTank in = inputTank();
            return operational && in != null && isFluidValid(0, resource) ? in.fill(resource, action) : 0;
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            return product.drain(resource, action);
        }
        @Override public FluidStack drain(int amount, FluidAction action) {
            return product.drain(amount, action);
        }
    };

    public ReactorPanelBlockEntity(BlockPos pos, BlockState state) {
        super(MicroFab.REACTOR_PANEL_BE.get(), pos, state);
    }

    @Nullable public IItemHandler itemPort(@Nullable Direction side) {
        return side == getBlockState().getValue(ReactorPanelBlock.FACING).getOpposite() ? null : items;
    }
    @Nullable public IFluidHandler fluidPort(@Nullable Direction side) {
        return side == getBlockState().getValue(ReactorPanelBlock.FACING).getOpposite() ? null : fluids;
    }

    public IItemHandler tankItemPort() { return items; }
    public IFluidHandler tankFluidPort() { return fluids; }
    public boolean isDetached() { return detaching; }
    public boolean isOperational() { return operational; }
    public Reaction selectedReaction() { return reaction; }
    public int currentProgress() { return progress; }
    public int tankVolume() { return volume; }
    public int inputSlotCount() { return inputs.getSlots(); }
    public int outputSlotCount() { return outputs.getSlots(); }
    public int inputSlotLimit() { return inputSlots; }
    public int outputSlotLimit() { return outputSlots; }
    public ItemStackHandler guiInputs() { return inputs; }
    public ItemStackHandler guiOutputs() { return outputs; }
    @Nullable public FluidTank guiTank(int tank) { return tank == 0 ? inputTank() : tank == 1 ? product : null; }

    @Nullable private FluidTankBlockEntity controller() {
        if (level == null) return null;
        BlockPos support = worldPosition.relative(getBlockState().getValue(ReactorPanelBlock.FACING).getOpposite());
        if (!level.hasChunkAt(support) || !(level.getBlockEntity(support) instanceof FluidTankBlockEntity part)) return null;
        if (!level.hasChunkAt(part.getController())) return null;
        return part.getControllerBE();
    }
    @Nullable private FluidTank inputTank() {
        FluidTankBlockEntity tank = controller();
        return tank == null || tank.boiler.isActive() ? null : tank.getTankInventory();
    }

    // Only the first attached panel may operate a tank. If two existing reactors merge,
    // a deterministic primary is selected without deleting the other panel's contents.
    @Nullable public static BlockPos findPanel(Level level, FluidTankBlockEntity tank) {
        BlockPos origin = tank.getBlockPos();
        int width = tank.getWidth(), height = tank.getHeight();
        for (int y = 0; y < height; y++) {
            for (int edge = 0; edge < width; edge++) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos p = switch (side) {
                        case NORTH -> origin.offset(edge, y, -1);
                        case SOUTH -> origin.offset(edge, y, width);
                        case WEST -> origin.offset(-1, y, edge);
                        case EAST -> origin.offset(width, y, edge);
                        default -> throw new IllegalStateException();
                    };
                    if (!level.hasChunkAt(p)) continue;
                    if (level.getBlockEntity(p) instanceof ReactorPanelBlockEntity panel
                            && panel.getBlockState().getValue(ReactorPanelBlock.FACING) == side) return p;
                }
            }
        }
        return null;
    }

    private void refresh(FluidTankBlockEntity tank) {
        boolean enabled = tank != null && !tank.boiler.isActive()
                && worldPosition.equals(findPanel(level, tank)) && !detaching;
        int newVolume = tank == null ? 1 : Math.max(1, tank.getTotalTankSize());
        int capacity = tank == null ? 1000 : tank.getTankInventory().getCapacity();
        boolean changed = volume != newVolume || enabled != operational || product.getCapacity() != capacity
                || (tank != null && !tank.getBlockPos().equals(lastController));
        if (changed) {
            volume = newVolume;
            inputSlots = newVolume * 2;
            outputSlots = newVolume;
            inputs.resizePreserving(inputSlots);
            outputs.resizePreserving(outputSlots);
            product.setCapacity(capacity);
            operational = enabled;
            level.invalidateCapabilities(worldPosition);
            setChanged();
        }
        if (enabled) {
            if (!hasPreviousWindows) {
                previousWindows = Boolean.TRUE.equals(tank.getExtraData());
                hasPreviousWindows = true;
                setChanged();
            }
            ReactorTankIntegration.applyAppearance(tank, true, false, changed);
        } else if (tank != null && tank.boiler.isActive() && changed) {
            ReactorTankIntegration.applyAppearance(tank, false, false, true);
        }
        lastController = tank == null ? null : tank.getBlockPos();
    }

    public void detach() {
        FluidTankBlockEntity tank = controller();
        detaching = true;
        operational = false;
        if (tank != null && worldPosition.equals(findPanel(level, tank))) {
            ReactorTankIntegration.applyAppearance(tank, false, hasPreviousWindows && previousWindows, true);
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ReactorPanelBlockEntity panel) {
        FluidTankBlockEntity tank = panel.controller();
        if (tank == null || !tank.getBlockPos().equals(panel.lastController)
                || tank.getTotalTankSize() != panel.volume || level.getGameTime() % 10 == 0) panel.refresh(tank);
        if (!panel.operational || tank == null || tank.boiler.isActive()) return;
        FluidTank in = tank.getTankInventory();
        if (!panel.ready(tank, in)) {
            if (panel.progress != 0) { panel.progress = 0; panel.setChanged(); }
            return;
        }
        panel.progress += panel.volume;
        while (panel.progress >= panel.reaction.duration) {
            if (!panel.ready(tank, in)) { panel.progress = 0; break; }
            panel.complete(in);
            panel.progress -= panel.reaction.duration;
        }
        panel.setChanged();
    }

    private static boolean heated(FluidTankBlockEntity tank) {
        Level level = tank.getLevel();
        BlockPos base = tank.getBlockPos();
        for (int x = 0; x < tank.getWidth(); x++) for (int z = 0; z < tank.getWidth(); z++) {
            BlockPos p = base.offset(x, -1, z);
            if (level.hasChunkAt(p) && BoilerHeater.findHeat(level, p, level.getBlockState(p)) > 0) return true;
        }
        return false;
    }

    private boolean ready(FluidTankBlockEntity tank, FluidTank in) {
        FluidStack fluid = reaction.fluidInput();
        if (in.drain(fluid, IFluidHandler.FluidAction.SIMULATE).getAmount() != fluid.getAmount()) return false;
        for (ItemStack needed : reaction.inputs()) if (!hasItems(needed)) return false;
        FluidStack fluidOut = reaction.fluidOutput();
        if (!fluidOut.isEmpty() && product.fill(fluidOut, IFluidHandler.FluidAction.SIMULATE) != fluidOut.getAmount()) return false;
        ItemStack itemOut = reaction.itemOutput();
        if (!itemOut.isEmpty() && !insertAcross(outputs, outputSlots, itemOut, true).isEmpty()) return false;
        return !reaction.heated || heated(tank);
    }

    private void complete(FluidTank in) {
        for (ItemStack needed : reaction.inputs()) {
            int remaining = needed.getCount();
            for (int i = 0; i < inputs.getSlots() && remaining > 0; i++) {
                ItemStack stack = inputs.getStackInSlot(i);
                if (stack.is(needed.getItem()))
                    remaining -= inputs.extractItem(i, remaining, false).getCount();
            }
        }
        in.drain(reaction.fluidInput(), IFluidHandler.FluidAction.EXECUTE);
        FluidStack fluidOut = reaction.fluidOutput();
        if (!fluidOut.isEmpty()) product.fill(fluidOut, IFluidHandler.FluidAction.EXECUTE);
        ItemStack itemOut = reaction.itemOutput();
        if (!itemOut.isEmpty()) insertAcross(outputs, outputSlots, itemOut, false);
    }

    private boolean hasItems(ItemStack needed) {
        int remaining = needed.getCount();
        for (int i = 0; i < inputs.getSlots(); i++) {
            ItemStack stack = inputs.getStackInSlot(i);
            if (stack.is(needed.getItem())) remaining -= stack.getCount();
            if (remaining <= 0) return true;
        }
        return false;
    }

    private static ItemStack insertAcross(Storage storage, int slots, ItemStack stack, boolean simulate) {
        ItemStack remainder = stack;
        for (int i = 0; i < slots && !remainder.isEmpty(); i++) remainder = storage.insertItem(i, remainder, simulate);
        return remainder;
    }
    public void selectReaction(Reaction selected) {
        if (reaction != selected) {
            reaction = selected;
            progress = 0;
            setChanged();
        }
    }
    public void selectNext(Player player) {
        selectReaction(reaction.next());
    }
    public void dropContents() {
        if (level == null) return;
        for (Storage s : new Storage[]{inputs, outputs}) {
            for (int i = 0; i < s.getSlots(); i++) {
                ItemStack stack = s.getStackInSlot(i);
                if (!stack.isEmpty()) Block.popResource(level, worldPosition, stack.copy());
            }
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putString("Recipe", reaction.id);
        tag.putBoolean("HasPreviousWindows", hasPreviousWindows);
        tag.putBoolean("PreviousWindows", previousWindows);
        tag.putInt("Progress", progress);
        tag.putInt("Volume", volume);
        tag.putInt("FluidCapacity", product.getCapacity());
        tag.put("Inputs", inputs.serializeNBT(provider));
        tag.put("Outputs", outputs.serializeNBT(provider));
        tag.put("Product", product.writeToNBT(provider, new CompoundTag()));
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        reaction = Reaction.byId(tag.getString("Recipe"));
        hasPreviousWindows = tag.getBoolean("HasPreviousWindows");
        previousWindows = tag.getBoolean("PreviousWindows");
        progress = Math.max(0, Math.min(tag.getInt("Progress"), reaction.duration - 1));
        volume = Math.max(1, tag.getInt("Volume"));
        inputSlots = volume * 2;
        outputSlots = volume;
        inputs.deserializeNBT(provider, tag.getCompound("Inputs"));
        outputs.deserializeNBT(provider, tag.getCompound("Outputs"));
        inputs.resizePreserving(inputSlots);
        outputs.resizePreserving(outputSlots);
        product.setCapacity(Math.max(1000, tag.getInt("FluidCapacity")));
        product.readFromNBT(provider, tag.getCompound("Product"));
        operational = false;
        lastController = null;
    }

    private final class Storage extends ItemStackHandler {
        Storage(int size) { super(size); }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        void resizePreserving(int wanted) {
            int size = wanted;
            for (int i = stacks.size() - 1; i >= wanted; i--) {
                if (!stacks.get(i).isEmpty()) { size = i + 1; break; }
            }
            if (size == stacks.size()) return;
            var old = stacks;
            setSize(size);
            for (int i = 0; i < Math.min(size, old.size()); i++) stacks.set(i, old.get(i));
        }
    }
}
