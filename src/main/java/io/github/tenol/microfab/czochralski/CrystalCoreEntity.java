package io.github.tenol.microfab.czochralski;

import com.simibubi.create.content.kinetics.gearbox.GearboxBlockEntity;
import com.simibubi.create.content.kinetics.gearbox.GearboxBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class CrystalCoreEntity extends GearboxBlockEntity {
    public static final int WORK = 76800; // 60 seconds at 64 RPM
    private Direction facing;
    private double progress;
    private int superheated;
    private boolean complete;
    public final ItemStackHandler items = new ItemStackHandler(3) {
        @Override public int getSlotLimit(int slot) { return slot == 0 ? 16 : 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 ? stack.is(MicroFab.POLYCRYSTALLINE_SILICON.get())
                    : slot == 1 && stack.is(MicroFab.LOW_GRADE_MONOCRYSTALLINE_INGOT.get());
        }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    public CrystalCoreEntity(BlockPos pos, BlockState state) { super(MicroFab.CRYSTAL_CORE_BE.get(), pos, state); }

    private static Block createBlock(String path) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", path));
    }

    // core is layer 4 center; all rotations are around the vertical axis.
    private BlockPos expectedMismatch(Direction front) {
        Direction right = front.getClockWise();
        for (int y = -2; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            BlockPos p = worldPosition.relative(front, z).relative(right, x).above(y);
            BlockState s = level.getBlockState(p);
            if (y == -1 && x == 0 && z == 0) {
                if (!s.is(createBlock("fluid_tank"))) return p;
            } else if (y == 0 && x == 0 && z == 1) {
                if (!s.is(MicroFab.CRYSTAL_PANEL.get())) return p;
            } else if (y == 0 && z == 0 && x != 0) {
                if (!(s.getBlock() instanceof GearboxBlock gearbox)
                        || !gearbox.hasShaftTowards(level, p, s, right.getOpposite())) return p;
            } else if (y == 0 && x == 0 && z == 0) {
                if (!s.is(MicroFab.CRYSTAL_CORE.get())) return p;
            } else if (!s.is(createBlock("industrial_iron_block"))) return p;
        }
        return null;
    }
    private boolean loaded() {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            if (!level.hasChunkAt(worldPosition.offset(x, 0, z))) return false;
        return true;
    }
    public boolean isPanel(BlockPos pos) {
        return level != null && !isRemoved() && loaded() && facing != null
                && worldPosition.relative(facing).equals(pos) && expectedMismatch(facing) == null;
    }
    public int heat() { return superheated; }
    public int percent() { return (int)(progress * 100 / WORK); }
    public int rpm() { return Math.round(Math.abs(getSpeed())); }
    public boolean formed() { return complete; }
    public boolean hasIngredients() {
        return items.getStackInSlot(0).getCount() == 16 && items.getStackInSlot(1).getCount() == 1;
    }
    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide || !loaded()) return;
        if (facing != null) {
            BlockPos missing = expectedMismatch(facing);
            if (missing != null) { dismantle(missing); facing = null; setChanged(); }
        }
        if (facing == null) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if (expectedMismatch(direction) == null) { facing = direction; setChanged(); break; }
            }
        }
        complete = facing != null;
        if (!complete) { superheated = 0; return; }
        superheated = 0;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockState burner = level.getBlockState(worldPosition.offset(x, -3, z));
            if (burner.getBlock() instanceof BlazeBurnerBlock && burner.getValue(BlazeBurnerBlock.HEAT_LEVEL) == BlazeBurnerBlock.HeatLevel.SEETHING) superheated++;
        }
        if (!hasIngredients()) {
            if (progress != 0) { progress = 0; setChanged(); }
            return;
        }
        if (superheated < 6) {
            if (progress != 0) { progress = 0; setChanged(); }
            return;
        }
        if (getSpeed() == 0 || !items.getStackInSlot(2).isEmpty()) return;
        progress += Math.abs(getSpeed());
        if (progress >= WORK) {
            items.extractItem(0, 16, false);
            items.extractItem(1, 1, false);
            items.setStackInSlot(2, new ItemStack(MicroFab.MONOCRYSTALLINE_INGOT.get()));
            progress = 0;
        }
        setChanged();
    }
    public void dismantle(BlockPos missing) {
        if (level == null || level.isClientSide) return;
        for (var player : level.players()) if (player instanceof ServerPlayer server
                && server.containerMenu instanceof CrystalMenu menu && menu.belongsTo(this)) server.closeContainer();
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty()) Containers.dropItemStack(level, missing.getX()+.5, missing.getY()+.5, missing.getZ()+.5, stack.copy());
            items.setStackInSlot(i, ItemStack.EMPTY);
        }
        progress = 0; complete = false; setChanged();
    }
    @Override public void destroy() {
        dismantle(worldPosition);
        super.destroy();
    }
    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);
        if (!clientPacket) {
            tag.put("CrystalItems", items.serializeNBT(lookup));
            tag.putDouble("CrystalProgress", progress);
            if (facing != null) tag.putString("CrystalFacing", facing.getName());
        }
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        if (!clientPacket) {
            items.deserializeNBT(lookup, tag.getCompound("CrystalItems"));
            if (items.getSlots() != 3) items.setSize(3);
            progress = Math.max(0, Math.min(WORK - 1, tag.getDouble("CrystalProgress")));
            facing = Direction.byName(tag.getString("CrystalFacing"));
            if (facing != null && !facing.getAxis().isHorizontal()) facing = null;
        }
    }
}
