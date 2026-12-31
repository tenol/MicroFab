package io.github.tenol.microfab.reactor;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

import javax.annotation.Nullable;

public final class ReactorMenu extends AbstractContainerMenu {
    public static final int PAGE_SIZE = 9;
    public static final int PREVIOUS = 0, NEXT = 1, SELECT_RECIPE = 2, INPUT_BUCKET = 3, OUTPUT_BUCKET = 4;
    private static final int PAGE = 0, INPUT_COUNT = 1, OUTPUT_COUNT = 2, INPUT_LIMIT = 3, OUTPUT_LIMIT = 4,
            RECIPE = 5, PROGRESS = 6, VOLUME = 7, ACTIVE = 8, FLUIDS = 9, STRIDE = 6, DATA_SIZE = FLUIDS + 2 * STRIDE;

    @Nullable private final ReactorPanelBlockEntity panel;
    private final ContainerData data;
    private int page;
    private final ItemStackHandler clientInput = new ItemStackHandler(PAGE_SIZE);
    private final ItemStackHandler clientOutput = new ItemStackHandler(PAGE_SIZE);

    public ReactorMenu(int id, Inventory inventory) { this(id, inventory, null); }
    public ReactorMenu(int id, Inventory inventory, @Nullable ReactorPanelBlockEntity panel) {
        super(MicroFab.REACTOR_MENU.get(), id);
        this.panel = panel;
        this.data = panel == null ? new SimpleContainerData(DATA_SIZE) : new ContainerData() {
            @Override public int get(int index) {
                if (index >= FLUIDS) {
                    int tankIndex = (index - FLUIDS) / STRIDE;
                    int field = (index - FLUIDS) % STRIDE;
                    FluidTank tank = panel.guiTank(tankIndex);
                    int fluid = tank == null || tank.isEmpty() ? BuiltInRegistries.FLUID.getId(Fluids.EMPTY)
                            : BuiltInRegistries.FLUID.getId(tank.getFluid().getFluid());
                    int amount = tank == null ? 0 : tank.getFluidAmount();
                    int capacity = tank == null ? 0 : tank.getCapacity();
                    return switch (field) {
                        case 0 -> fluid & 0xFFFF;
                        case 1 -> fluid >>> 16;
                        case 2 -> amount & 0xFFFF;
                        case 3 -> amount >>> 16;
                        case 4 -> capacity & 0xFFFF;
                        case 5 -> capacity >>> 16;
                        default -> 0;
                    };
                }
                return switch (index) {
                    case PAGE -> page;
                    case INPUT_COUNT -> panel.inputSlotCount();
                    case OUTPUT_COUNT -> panel.outputSlotCount();
                    case INPUT_LIMIT -> panel.inputSlotLimit();
                    case OUTPUT_LIMIT -> panel.outputSlotLimit();
                    case RECIPE -> panel.selectedReaction().ordinal();
                    case PROGRESS -> Math.min(100, panel.currentProgress() * 100 / panel.selectedReaction().duration);
                    case VOLUME -> panel.tankVolume();
                    case ACTIVE -> panel.isOperational() ? 1 : 0;
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_SIZE; }
        };
        addDataSlots(data);
        for (int storage = 0; storage < 2; storage++) {
            PageHandler handler = new PageHandler(storage == 0);
            for (int i = 0; i < PAGE_SIZE; i++) {
                addSlot(new SlotItemHandler(handler, i, 9 + i * 18, storage == 0 ? 56 : 91) {
                    @Override public void setChanged() {
                        super.setChanged();
                        if (panel != null) panel.setChanged();
                    }
                });
            }
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, col + row * 9 + 9, 27 + col * 18, 152 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 27 + col * 18, 210));
    }

    private int read32(int index) { return (data.get(index) & 0xFFFF) | ((data.get(index + 1) & 0xFFFF) << 16); }
    public int currentPage() { return data.get(PAGE); }
    public int pages() { return Math.max(1, (Math.max(data.get(INPUT_COUNT), data.get(OUTPUT_COUNT)) + PAGE_SIZE - 1) / PAGE_SIZE); }
    public int volume() { return data.get(VOLUME); }
    public int progress() { return data.get(PROGRESS); }
    public boolean active() { return data.get(ACTIVE) != 0; }
    public Reaction reaction() { return Reaction.values()[Math.max(0, Math.min(Reaction.values().length - 1, data.get(RECIPE)))]; }
    public int fluidAmount(int tank) { return read32(FLUIDS + tank * STRIDE + 2); }
    public int fluidCapacity(int tank) { return read32(FLUIDS + tank * STRIDE + 4); }
    public FluidStack fluid(int tank) {
        Fluid fluid = BuiltInRegistries.FLUID.byId(read32(FLUIDS + tank * STRIDE));
        return fluid == null || fluid == Fluids.EMPTY || fluidAmount(tank) <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, fluidAmount(tank));
    }
    public boolean available(int group, int slot) {
        return currentPage() * PAGE_SIZE + slot < data.get(group == 0 ? INPUT_COUNT : OUTPUT_COUNT);
    }

    @Override public boolean stillValid(Player player) {
        return panel == null || !panel.isRemoved() && !panel.isDetached()
                && player.distanceToSqr(panel.getBlockPos().getCenter()) <= 64;
    }

    @Override public void broadcastChanges() {
        if (panel != null) page = Math.max(0, Math.min(page, pages() - 1));
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (panel == null || !stillValid(player)) return false;
        switch (id) {
            case PREVIOUS -> page = Math.max(0, page - 1);
            case NEXT -> page = Math.min(pages() - 1, page + 1);
            case SELECT_RECIPE -> panel.selectReaction(panel.selectedReaction().next());
            case INPUT_BUCKET, OUTPUT_BUCKET -> {
                if (!exchangeBucket(player, panel.guiTank(id == INPUT_BUCKET ? 0 : 1))) return false;
            }
            default -> { return false; }
        }
        broadcastChanges();
        return true;
    }

    // The carried bucket is a normal vanilla BucketItem; operations are exactly one bucket (1000 mB).
    private boolean exchangeBucket(Player player, @Nullable FluidTank tank) {
        ItemStack carried = getCarried();
        if (tank == null || carried.isEmpty() || !(carried.getItem() instanceof BucketItem)) return false;
        var bucket = FluidUtil.getFluidHandler(carried.copyWithCount(1)).orElse(null);
        if (bucket == null) return false;
        FluidStack contained = bucket.drain(1000, FluidAction.SIMULATE);
        if (!contained.isEmpty()) {
            if (contained.getAmount() != 1000 || tank.fill(contained, FluidAction.SIMULATE) != 1000) return false;
            FluidStack drained = bucket.drain(1000, FluidAction.EXECUTE);
            if (drained.getAmount() != 1000) return false;
            tank.fill(drained, FluidAction.EXECUTE);
        } else {
            FluidStack available = tank.drain(1000, FluidAction.SIMULATE);
            if (available.getAmount() != 1000 || bucket.fill(available, FluidAction.SIMULATE) != 1000) return false;
            if (bucket.fill(available, FluidAction.EXECUTE) != 1000) return false;
            tank.drain(available, FluidAction.EXECUTE);
        }
        ItemStack result = bucket.getContainer().copy();
        if (carried.getCount() == 1) setCarried(result);
        else {
            carried.shrink(1);
            player.getInventory().placeItemBackInInventory(result);
        }
        panel.setChanged();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < PAGE_SIZE * 2) {
            if (!moveItemStackTo(stack, PAGE_SIZE * 2, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, PAGE_SIZE, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return original;
    }

    private final class PageHandler implements IItemHandlerModifiable {
        private final boolean input;
        PageHandler(boolean input) { this.input = input; }
        private ItemStackHandler storage() { return panel == null ? (input ? clientInput : clientOutput) : input ? panel.guiInputs() : panel.guiOutputs(); }
        private int index(int slot) { return panel == null ? slot : page * PAGE_SIZE + slot; }
        private boolean present(int slot) { return slot >= 0 && slot < PAGE_SIZE && index(slot) < storage().getSlots(); }
        private boolean allowed(int slot) { return present(slot) && currentPage() * PAGE_SIZE + slot < data.get(input ? INPUT_LIMIT : OUTPUT_LIMIT); }
        @Override public int getSlots() { return PAGE_SIZE; }
        @Override public ItemStack getStackInSlot(int slot) { return present(slot) ? storage().getStackInSlot(index(slot)) : ItemStack.EMPTY; }
        @Override public void setStackInSlot(int slot, ItemStack stack) {
            if (present(slot)) storage().setStackInSlot(index(slot), stack);
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return allowed(slot) ? storage().insertItem(index(slot), stack, simulate) : stack;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return present(slot) ? storage().extractItem(index(slot), amount, simulate) : ItemStack.EMPTY;
        }
        @Override public int getSlotLimit(int slot) { return allowed(slot) ? 64 : 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return allowed(slot); }
    }
}
