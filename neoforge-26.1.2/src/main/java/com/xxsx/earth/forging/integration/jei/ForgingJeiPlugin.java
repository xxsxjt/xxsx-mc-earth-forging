package com.xxsx.earth.forging.integration.jei;

import com.xxsx.earth.forging.EarthForging;
import com.xxsx.earth.forging.integration.jei.ForgingProcessJeiCategory.ForgingStepRecipe;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Optional JEI plugin for Earth: Forging v0.5.0.
 * Compiled against compileOnly JEI API so the mod remains 100% playable without JEI installed.
 */
@JeiPlugin
public final class ForgingJeiPlugin implements IModPlugin {

    @Override
    public Identifier getPluginUid() {
        return EarthForging.id("jei_plugin");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new ForgingProcessJeiCategory(
                registration.getJeiHelpers().getGuiHelper(),
                EarthForging.SMITHING_ANVIL_STATION.get()
        ));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        List<ForgingStepRecipe> steps = List.of(
                new ForgingStepRecipe(
                        "crucible_smelting",
                        List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.RAW_IRON)),
                        List.of(new ItemStack(EarthForging.CRUCIBLE_POT.get())),
                        new ItemStack(EarthForging.FORGE_HEARTH_ITEM.get()),
                        new ItemStack(EarthForging.ALLOY_BILLET.get()),
                        "jei.earth_forging.step.crucible_smelt.title",
                        "jei.earth_forging.step.crucible_smelt.detail"
                ),
                new ForgingStepRecipe(
                        "hearth_reheat",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(Items.COAL), new ItemStack(Items.CHARCOAL)),
                        new ItemStack(EarthForging.FORGE_HEARTH_ITEM.get()),
                        new ItemStack(EarthForging.ALLOY_BILLET.get()),
                        "jei.earth_forging.step.hearth_reheat.title",
                        "jei.earth_forging.step.hearth_reheat.detail"
                ),
                new ForgingStepRecipe(
                        "damascus_folding",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FLUX_POWDER.get()), new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_BILLET.get()),
                        "jei.earth_forging.step.damascus_fold.title",
                        "jei.earth_forging.step.damascus_fold.detail"
                ),
                new ForgingStepRecipe(
                        "damascus_longsword",
                        List.of(new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                        "jei.earth_forging.step.forge_longsword.title",
                        "jei.earth_forging.step.forge_longsword.detail"
                ),
                new ForgingStepRecipe(
                        "damascus_war_pick",
                        List.of(new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_WAR_PICK.get()),
                        "jei.earth_forging.step.forge_war_pick.title",
                        "jei.earth_forging.step.forge_war_pick.detail"
                ),
                new ForgingStepRecipe(
                        "quench_immersion",
                        List.of(new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()), new ItemStack(EarthForging.DAMASCUS_WAR_PICK.get())),
                        List.of(new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.HONEY_BOTTLE), new ItemStack(Items.KELP)),
                        new ItemStack(EarthForging.QUENCH_TROUGH_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                        "jei.earth_forging.step.quench.title",
                        "jei.earth_forging.step.quench.detail"
                ),
                new ForgingStepRecipe(
                        "pommel_and_grind",
                        List.of(new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()), new ItemStack(EarthForging.DAMASCUS_WAR_PICK.get())),
                        List.of(new ItemStack(EarthForging.MASTERWORK_POMMEL.get()), new ItemStack(EarthForging.WHETSTONE.get())),
                        new ItemStack(EarthForging.GRINDSTONE_WHEEL_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                        "jei.earth_forging.step.finish.title",
                        "jei.earth_forging.step.finish.detail"
                )
        );
        registration.addRecipes(ForgingProcessJeiCategory.RECIPE_TYPE, steps);

        registration.addItemStackInfo(
                new ItemStack(EarthForging.SMITHING_TONGS.get()),
                Component.translatable("jei.earth_forging.info.tongs").withStyle(ChatFormatting.GOLD)
        );
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addCraftingStation(ForgingProcessJeiCategory.RECIPE_TYPE, EarthForging.FORGE_HEARTH.get());
        registration.addCraftingStation(ForgingProcessJeiCategory.RECIPE_TYPE, EarthForging.SMITHING_ANVIL_STATION.get());
        registration.addCraftingStation(ForgingProcessJeiCategory.RECIPE_TYPE, EarthForging.QUENCH_TROUGH.get());
        registration.addCraftingStation(ForgingProcessJeiCategory.RECIPE_TYPE, EarthForging.GRINDSTONE_WHEEL.get());
        registration.addCraftingStation(ForgingProcessJeiCategory.RECIPE_TYPE, EarthForging.BELLOWS_BLOCK.get());
    }
}
