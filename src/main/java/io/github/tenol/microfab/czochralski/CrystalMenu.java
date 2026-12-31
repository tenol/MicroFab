package io.github.tenol.microfab.czochralski;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class CrystalMenu extends AbstractContainerMenu {
    private final CrystalCoreEntity core;
    private final BlockPos panel;
    private final ContainerData data;
    public CrystalMenu(int id, Inventory inv) { this(id, inv, null, null); }
    public CrystalMenu(int id, Inventory inv, CrystalCoreEntity core, BlockPos panel) {
        super(MicroFab.CRYSTAL_MENU.get(), id);
        this.core = core;
        this.panel = panel;
        var items = core != null ? core.items : new ItemStackHandler(3) {
            @Override public int getSlotLimit(int slot) { return slot == 0 ? 16 : 1; }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 0 ? stack.is(MicroFab.POLYCRYSTALLINE_SILICON.get())
                        : slot == 1 && stack.is(MicroFab.LOW_GRADE_MONOCRYSTALLINE_INGOT.get());
            }
        };
        data = core == null ? new SimpleContainerData(3) : new ContainerData() {
            @Override public int get(int i) { return switch(i) { case 0 -> core.percent(); case 1 -> core.rpm(); case 2 -> core.heat(); default -> 0; }; }
            @Override public void set(int i, int v) {}
            @Override public int getCount() { return 3; }
        };
        addDataSlots(data);
        int[] positions = {24, 54, 134};
        for (int i = 0; i < 3; i++) addSlot(new SlotItemHandler(items, i, positions[i], 30) {
            @Override public void setChanged() {
                super.setChanged();
                if (core != null) core.setChanged();
            }
        });
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++)
            addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 93 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, 151));
    }
    public int progress() { return data.get(0); }
    public int rpm() { return data.get(1); }
    public int heat() { return data.get(2); }
    public boolean belongsTo(CrystalCoreEntity be) { return core == be; }
    @Override public boolean stillValid(Player player) {
        return core == null || (core.isPanel(panel) && player.distanceToSqr(panel.getX()+.5, panel.getY()+.5, panel.getZ()+.5) <= 64);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < 3 ? !moveItemStackTo(stack, 3, 39, true) : !moveItemStackTo(stack, 0, 2, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
