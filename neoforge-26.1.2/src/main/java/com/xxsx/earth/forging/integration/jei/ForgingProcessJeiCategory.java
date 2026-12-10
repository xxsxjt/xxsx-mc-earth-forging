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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * Optional JEI recipe category exposing all physical Earth: Forging workshop crafts with clean multi-line wrapping.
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
        this.background = guiHelper.createBlankDrawable(176, 84);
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
        builder.addSlot(RecipeIngredientRole.INPUT, 6, 20)
                .addItemStacks(recipe.primaryInputs())
                .setStandardSlotBackground();
        if (!recipe.catalystOrTools().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.INPUT, 36, 20)
                    .addItemStacks(recipe.catalystOrTools())
                    .setStandardSlotBackground();
        }
        builder.addSlot(RecipeIngredientRole.CRAFTING_STATION, 78, 20)
                .add(recipe.stationIcon())
                .setStandardSlotBackground();
        builder.addSlot(RecipeIngredientRole.OUTPUT, 138, 20)
                .add(recipe.output())
                .setOutputSlotBackground();
    }

    @Override
    public void draw(ForgingStepRecipe recipe, IRecipeSlotsView slots, GuiGraphicsExtractor g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        g.text(font, Component.translatable(recipe.titleKey()), 4, 4, 0xFFFFC870);
        if (!recipe.catalystOrTools().isEmpty()) {
            g.text(font, "+", 26, 25, 0xFFE8DFAF);
        }
        g.text(font, "@", 62, 25, 0xFFAAD8FF);
        g.text(font, "->", 108, 25, 0xFFFFD98A);

        List<FormattedCharSequence> wrapped = font.split(Component.translatable(recipe.detailKey()), 168);
        int y = 46;
        for (int i = 0; i < Math.min(3, wrapped.size()); i++) {
            g.text(font, wrapped.get(i), 4, y, 0xFFE6E6E6);
            y += 11;
        }
    }
}
