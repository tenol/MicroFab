package io.github.tenol.microfab.compat;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.reactor.Reaction;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

// Only JEI loads this class. It is not a mandatory dependency of MicroFab.
@JeiPlugin
public final class MicroFabJeiPlugin implements IModPlugin {
    private static final RecipeType<Reaction> TYPE = RecipeType.create(MicroFab.MOD_ID, "chemical_reactor", Reaction.class);

    private enum CrystalRecipe { SINGLE }
    private static final RecipeType<CrystalRecipe> CRYSTAL_TYPE = RecipeType.create(MicroFab.MOD_ID, "czochralski", CrystalRecipe.class);

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(MicroFab.MOD_ID, "jei");
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper()), new CrystalCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(TYPE, List.of(Reaction.values()));
        registration.addRecipes(CRYSTAL_TYPE, List.of(CrystalRecipe.SINGLE));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(MicroFab.REACTOR_PANEL_ITEM.get(), TYPE);
        registration.addRecipeCatalyst(MicroFab.CRYSTAL_PANEL_ITEM.get(), CRYSTAL_TYPE);
        registration.addRecipeCatalyst(MicroFab.CRYSTAL_CORE_ITEM.get(), CRYSTAL_TYPE);
    }

    private static final class CrystalCategory implements IRecipeCategory<CrystalRecipe> {
        private final IDrawable icon;
        CrystalCategory(IGuiHelper gui) {
            icon = gui.createDrawableItemStack(new ItemStack(MicroFab.CRYSTAL_CORE_ITEM.get()));
        }
        @Override public RecipeType<CrystalRecipe> getRecipeType() { return CRYSTAL_TYPE; }
        @Override public Component getTitle() { return Component.translatable("category.microfab.czochralski"); }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return 130; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public ResourceLocation getRegistryName(CrystalRecipe recipe) {
            return ResourceLocation.fromNamespaceAndPath(MicroFab.MOD_ID, "czochralski/monocrystalline_ingot");
        }
        @Override public void setRecipe(IRecipeLayoutBuilder builder, CrystalRecipe recipe, IFocusGroup focus) {
            builder.addInputSlot(8, 74).setStandardSlotBackground().addItemStack(new ItemStack(MicroFab.POLYCRYSTALLINE_SILICON.get(), 16));
            builder.addInputSlot(30, 74).setStandardSlotBackground().addItemStack(new ItemStack(MicroFab.LOW_GRADE_MONOCRYSTALLINE_INGOT.get()));
            builder.addOutputSlot(143, 74).setOutputSlotBackground().addItemStack(new ItemStack(MicroFab.MONOCRYSTALLINE_INGOT.get()));
        }
        @Override public void draw(CrystalRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            ProductionAnimations.crystal(graphics);
            AllGuiTextures.JEI_LONG_ARROW.render(graphics, 58, 77);
            var font = Minecraft.getInstance().font;
            String[] keys = {"heat", "time", "stress"};
            for (int i=0; i<keys.length; i++) graphics.drawString(font, Component.translatable("jei.microfab.crystal."+keys[i]), 3, 96+10*i, i==0?0xC16C1C:0x606060, false);
        }
    }

    private static final class Category implements IRecipeCategory<Reaction> {
        private final IDrawable icon;
        Category(IGuiHelper gui) {
            icon = gui.createDrawableItemStack(new ItemStack(MicroFab.REACTOR_PANEL_ITEM.get()));
        }

        @Override public RecipeType<Reaction> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return Component.translatable("category.microfab.chemical_reactor"); }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return 82; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public ResourceLocation getRegistryName(Reaction recipe) {
            return ResourceLocation.fromNamespaceAndPath(MicroFab.MOD_ID, "chemical_reactor/" + recipe.id);
        }
        @Override public void setRecipe(IRecipeLayoutBuilder builder, Reaction recipe, IFocusGroup focus) {
            ItemStack[] inputs = recipe.inputs();
            for (int i = 0; i < inputs.length; i++) {
                builder.addInputSlot(8 + 20 * i, 59).setStandardSlotBackground().addItemStack(inputs[i]);
            }
            FluidStack fluidIn = recipe.fluidInput();
            builder.addInputSlot(8 + 20 * inputs.length, 59).setStandardSlotBackground()
                    .setFluidRenderer(250, true, 16, 16).addFluidStack(fluidIn.getFluid(), fluidIn.getAmount());
            FluidStack fluidOut = recipe.fluidOutput();
            if (!fluidOut.isEmpty()) builder.addOutputSlot(143, 59).setOutputSlotBackground()
                    .setFluidRenderer(250, true, 16, 16).addFluidStack(fluidOut.getFluid(), fluidOut.getAmount());
            ItemStack itemOut = recipe.itemOutput();
            if (!itemOut.isEmpty()) builder.addOutputSlot(143, 59).setOutputSlotBackground().addItemStack(itemOut);
        }

        @Override public void draw(Reaction recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            ProductionAnimations.reactor(graphics, recipe);
            AllGuiTextures.JEI_ARROW.render(graphics, 88, 62);
        }
    }
}
