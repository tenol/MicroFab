package io.github.tenol.microfab.reactor;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public enum Reaction {
    CLEANING_REAGENT("cleaning_reagent", 100, false),
    POLYCRYSTALLINE_SILICON("polycrystalline_silicon", 160, true),
    CLEANED_SILICON_WAFER("cleaned_silicon_wafer", 120, false);

    public final String id;
    public final int duration;
    public final boolean heated;

    Reaction(String id, int duration, boolean heated) {
        this.id = id;
        this.duration = duration;
        this.heated = heated;
    }

    public Component title() { return Component.translatable("reaction.microfab." + id); }
    public ItemStack[] inputs() {
        return switch (this) {
            case CLEANING_REAGENT -> new ItemStack[] { new ItemStack(Items.QUARTZ), new ItemStack(Items.REDSTONE) };
            case POLYCRYSTALLINE_SILICON -> new ItemStack[] { new ItemStack(MicroFab.TECHNICAL_SILICON.get(), 4) };
            case CLEANED_SILICON_WAFER -> new ItemStack[] { new ItemStack(MicroFab.RAW_SILICON_WAFER.get()) };
        };
    }
    public FluidStack fluidInput() {
        return new FluidStack(this == CLEANING_REAGENT ? Fluids.WATER : MicroFab.CLEANING_REAGENT.get(), 250);
    }
    public ItemStack itemOutput() {
        return switch (this) {
            case CLEANING_REAGENT -> ItemStack.EMPTY;
            case POLYCRYSTALLINE_SILICON -> new ItemStack(MicroFab.POLYCRYSTALLINE_SILICON.get(), 3);
            case CLEANED_SILICON_WAFER -> new ItemStack(MicroFab.CLEANED_SILICON_WAFER.get());
        };
    }
    public FluidStack fluidOutput() {
        return this == CLEANING_REAGENT ? new FluidStack(MicroFab.CLEANING_REAGENT.get(), 250) : FluidStack.EMPTY;
    }
    public static Reaction byId(String id) {
        for (Reaction r : values()) if (r.id.equals(id)) return r;
        return CLEANING_REAGENT;
    }
    public Reaction next() { return values()[(ordinal() + 1) % values().length]; }
}
