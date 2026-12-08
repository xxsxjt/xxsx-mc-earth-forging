package com.xxsx.earth.forging.integration.jei;

import com.xxsx.earth.forging.EarthForging;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * Optional JEI recipe category exposing all physical Earth: Forging workshop crafts.
 */
public final class ForgingProcessJeiCategory implements IRecipeCategory<ForgingProcessJeiCategory.ForgingStepRecipe> {

    public record ForgingStepRecipe(
            String id,
            List<ItemStack> primaryInputs,
            List<ItemStack> catalystOrTools,
            ItemStack stationIcon,
            ItemStack output,
            String titleKey,
            String detailKey
    ) {}

    public static final IRecipeType<ForgingStepRecipe> RECIPE_TYPE =
            IRecipeType.create(EarthForging.MODID, "physical_workshop", ForgingStepRecipe.class);

    private final IDrawableStatic background;
    private final IDrawable icon;

    public ForgingProcessJeiCategory(IGuiHelper guiHelper, ItemLike iconItem) {
        this.background = guiHelper.createBlankDrawable(170, 74);
        this.icon = guiHelper.createDrawableItemLike(iconItem);
    }

    @Override
    public IRecipeType<ForgingStepRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.earth_forging.category.workshop");
    }

    @Override
    public int getWidth() {
        return background.getWidth();
    }

    @Override
    public int getHeight() {
        return background.getHeight();
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ForgingStepRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 6, 22)
                .addItemStacks(recipe.primaryInputs())
                .setStandardSlotBackground();
        if (!recipe.catalystOrTools().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.INPUT, 34, 22)
                    .addItemStacks(recipe.catalystOrTools())
                    .setStandardSlotBackground();
        }
        builder.addSlot(RecipeIngredientRole.CRAFTING_STATION, 74, 22)
                .add(recipe.stationIcon())
                .setStandardSlotBackground();
        builder.addSlot(RecipeIngredientRole.OUTPUT, 134, 22)
                .add(recipe.output())
                .setOutputSlotBackground();
    }

    @Override
    public void draw(ForgingStepRecipe recipe, IRecipeSlotsView slots, GuiGraphicsExtractor g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        g.text(font, Component.translatable(recipe.titleKey()), 4, 4, 0xFFFFC870);
        if (!recipe.catalystOrTools().isEmpty()) {
            g.text(font, "+", 25, 27, 0xFFE8DFAF);
        }
        g.text(font, "@", 59, 27, 0xFFAAD8FF);
        g.text(font, "->", 104, 27, 0xFFFFD98A);

        String detail = Component.translatable(recipe.detailKey()).getString();
        if (font.width(detail) > 162) {
            detail = font.plainSubstrByWidth(detail, 159) + "...";
        }
        g.text(font, detail, 4, 54, 0xFFE6E6E6);
    }
}
