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
 * Optional JEI plugin for Earth: Forging v0.8.1.
 * Exposes the full multi-element crucible metallurgy + interactive Smithing Anvil minigame loop.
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
                        List.of(
                                new ItemStack(Items.IRON_INGOT),
                                new ItemStack(Items.COAL),
                                new ItemStack(Items.COPPER_INGOT),
                                new ItemStack(Items.GOLD_INGOT),
                                new ItemStack(Items.NETHERITE_SCRAP),
                                new ItemStack(Items.AMETHYST_SHARD),
                                new ItemStack(Items.QUARTZ)
                        ),
                        List.of(new ItemStack(EarthForging.CRUCIBLE_POT.get())),
                        new ItemStack(EarthForging.FORGE_HEARTH_ITEM.get()),
                        new ItemStack(EarthForging.ALLOY_BILLET.get()),
                        "jei.earth_forging.step.crucible_smelt.title",
                        "jei.earth_forging.step.crucible_smelt.detail"
                ),
                new ForgingStepRecipe(
                        "hearth_reheat",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(Items.COAL), new ItemStack(Items.CHARCOAL), new ItemStack(EarthForging.BELLOWS_BLOCK_ITEM.get())),
                        new ItemStack(EarthForging.FORGE_HEARTH_ITEM.get()),
                        new ItemStack(EarthForging.ALLOY_BILLET.get()),
                        "jei.earth_forging.step.hearth_reheat.title",
                        "jei.earth_forging.step.hearth_reheat.detail"
                ),
                new ForgingStepRecipe(
                        "damascus_folding",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(
                                new ItemStack(EarthForging.FLUX_POWDER.get()),
                                new ItemStack(Items.COAL),
                                new ItemStack(Items.GOLD_INGOT),
                                new ItemStack(Items.COPPER_INGOT),
                                new ItemStack(Items.NETHERITE_SCRAP),
                                new ItemStack(Items.AMETHYST_SHARD)
                        ),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_BILLET.get()),
                        "jei.earth_forging.step.damascus_fold.title",
                        "jei.earth_forging.step.damascus_fold.detail"
                ),
                new ForgingStepRecipe(
                        "damascus_longsword",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                        "jei.earth_forging.step.forge_longsword.title",
                        "jei.earth_forging.step.forge_longsword.detail"
                ),
                new ForgingStepRecipe(
                        "damascus_war_pick",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_WAR_PICK.get()),
                        "jei.earth_forging.step.forge_war_pick.title",
                        "jei.earth_forging.step.forge_war_pick.detail"
                ),
                new ForgingStepRecipe(
                        "forged_battleaxe",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.FORGED_BATTLEAXE.get()),
                        "jei.earth_forging.step.forge_battleaxe.title",
                        "jei.earth_forging.step.forge_battleaxe.detail"
                ),
                new ForgingStepRecipe(
                        "forged_dagger",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.FORGED_DAGGER.get()),
                        "jei.earth_forging.step.forge_dagger.title",
                        "jei.earth_forging.step.forge_dagger.detail"
                ),
                new ForgingStepRecipe(
                        "forged_spear",
                        List.of(new ItemStack(EarthForging.ALLOY_BILLET.get()), new ItemStack(EarthForging.DAMASCUS_BILLET.get())),
                        List.of(new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.FORGED_SPEAR.get()),
                        "jei.earth_forging.step.forge_spear.title",
                        "jei.earth_forging.step.forge_spear.detail"
                ),
                new ForgingStepRecipe(
                        "quench_immersion",
                        List.of(
                                new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                                new ItemStack(EarthForging.DAMASCUS_WAR_PICK.get()),
                                new ItemStack(EarthForging.FORGED_BATTLEAXE.get()),
                                new ItemStack(EarthForging.FORGED_DAGGER.get()),
                                new ItemStack(EarthForging.FORGED_SPEAR.get())
                        ),
                        List.of(new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.LAVA_BUCKET), new ItemStack(Items.HONEY_BOTTLE), new ItemStack(Items.KELP), new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.QUARTZ)),
                        new ItemStack(EarthForging.QUENCH_TROUGH_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                        "jei.earth_forging.step.quench.title",
                        "jei.earth_forging.step.quench.detail"
                ),
                new ForgingStepRecipe(
                        "pommel_rivet",
                        List.of(new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()), new ItemStack(EarthForging.DAMASCUS_WAR_PICK.get())),
                        List.of(new ItemStack(EarthForging.MASTERWORK_POMMEL.get()), new ItemStack(EarthForging.FORGING_HAMMER.get())),
                        new ItemStack(EarthForging.SMITHING_ANVIL_STATION_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                        "jei.earth_forging.step.pommel.title",
                        "jei.earth_forging.step.pommel.detail"
                ),
                new ForgingStepRecipe(
                        "grindstone_honing",
                        List.of(new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()), new ItemStack(EarthForging.DAMASCUS_WAR_PICK.get())),
                        List.of(new ItemStack(EarthForging.WHETSTONE.get())),
                        new ItemStack(EarthForging.GRINDSTONE_WHEEL_ITEM.get()),
                        new ItemStack(EarthForging.DAMASCUS_LONGSWORD.get()),
                        "jei.earth_forging.step.grind.title",
                        "jei.earth_forging.step.grind.detail"
                )
        );
        registration.addRecipes(ForgingProcessJeiCategory.RECIPE_TYPE, steps);

        registration.addItemStackInfo(
                new ItemStack(EarthForging.SMITHING_TONGS.get()),
                Component.translatable("jei.earth_forging.info.tongs").withStyle(ChatFormatting.GOLD)
        );
        registration.addItemStackInfo(
                new ItemStack(EarthForging.BELLOWS_BLOCK_ITEM.get()),
                Component.translatable("jei.earth_forging.info.bellows").withStyle(ChatFormatting.GOLD)
        );
        registration.addItemStackInfo(
                new ItemStack(EarthForging.QUENCH_TROUGH_ITEM.get()),
                Component.translatable("jei.earth_forging.info.quench_trough").withStyle(ChatFormatting.AQUA)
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
