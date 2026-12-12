package com.xxsx.earth.forging.client;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.forging.EarthForging;
import com.xxsx.earth.forging.ForgingAlloyCatalog;
import com.xxsx.earth.forging.ForgingBlockEntities;
import com.xxsx.earth.forging.ForgingDisciplineMath;
import com.xxsx.earth.forging.ForgingMetallurgy;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-only hooks for Earth: Forging v0.8.0.
 * Registers all 4 physical workshop BlockEntityRenderers, the interactive Smithing Anvil screen,
 * dynamic alloy+heat ItemTintSource, and complete composition/metallurgy tooltips.
 */
public final class EarthForgingClient {

    private EarthForgingClient() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(EarthForgingClient::registerBlockEntityRenderers);
        modEventBus.addListener(EarthForgingClient::registerMenuScreens);
        modEventBus.addListener(EarthForgingClient::registerItemTintSources);
        NeoForge.EVENT_BUS.addListener(EarthForgingClient::onItemTooltip);
    }

    private static void registerBlockEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ForgingBlockEntities.FORGE_HEARTH_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ForgingBlockEntities.SMITHING_ANVIL_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ForgingBlockEntities.QUENCH_TROUGH_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ForgingBlockEntities.GRINDSTONE_WHEEL_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
    }

    private static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(EarthForging.FORGE_HEARTH_MENU.get(), ForgeHearthScreen::new);
        event.register(EarthForging.SMITHING_ANVIL_MENU.get(), SmithingAnvilScreen::new);
    }

    private static void registerItemTintSources(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(EarthForging.id("alloy_tint"), AlloyTintSource.MAP_CODEC);
    }

    private static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();

        if (stack.is(EarthForging.FORGE_HEARTH_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.forge_hearth").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.BELLOWS_BLOCK_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.bellows").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.SMITHING_ANVIL_STATION_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.smithing_anvil_station").withStyle(ChatFormatting.GRAY));
        } else if (stack.is(EarthForging.QUENCH_TROUGH_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.quench_trough").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.GRINDSTONE_WHEEL_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.grindstone_wheel").withStyle(ChatFormatting.GRAY));
        } else if (stack.is(EarthForging.FORGING_HAMMER.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.forging_hammer").withStyle(ChatFormatting.GRAY));
        } else if (stack.is(EarthForging.SMITHING_TONGS.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.smithing_tongs").withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(EarthForging.WHETSTONE.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.whetstone").withStyle(ChatFormatting.GRAY));
        } else if (stack.is(EarthForging.CRUCIBLE_POT.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.crucible_pot").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.FLUX_POWDER.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.flux_powder").withStyle(ChatFormatting.WHITE));
        } else if (stack.is(EarthForging.MASTERWORK_POMMEL.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.masterwork_pommel").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.ALLOY_BILLET.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.alloy_billet").withStyle(ChatFormatting.GRAY));
        } else if (stack.is(EarthForging.DAMASCUS_BILLET.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.damascus_billet").withStyle(ChatFormatting.GRAY));
        } else if (stack.is(EarthForging.DAMASCUS_LONGSWORD.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.damascus_longsword").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.DAMASCUS_WAR_PICK.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.damascus_war_pick").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.FORGED_BATTLEAXE.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.item.forged_battleaxe").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.FORGED_DAGGER.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.item.forged_dagger").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.FORGED_SPEAR.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.item.forged_spear").withStyle(ChatFormatting.AQUA));
        }

        boolean isForgedWeapon = com.xxsx.earth.forging.ForgingWeaponAttributes.isForgedWeapon(stack);
        boolean isForgedBillet = stack.is(EarthForging.ALLOY_BILLET.get())
                || stack.is(EarthForging.DAMASCUS_BILLET.get());
        ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
        if (fs != null || isForgedWeapon || isForgedBillet) {
            appendWorkpieceMetrics(fs, lines, isForgedWeapon || (fs != null && fs.quenched() && stack.isDamageableItem()));
        }
    }

    private static void appendWorkpieceMetrics(ForgingState fs, List<Component> lines, boolean showCombatMetrics) {
        if (fs == null) {
            if (showCombatMetrics) {
                float mult = ForgingDisciplineMath.computeDamascusDamageMultiplier(null);
                lines.add(Component.translatable("tooltip.earth_forging.state.unquenched").withStyle(ChatFormatting.RED));
                lines.add(Component.translatable("tooltip.earth_forging.combat_multiplier",
                        String.format(Locale.ROOT, "%.2fx", mult)).withStyle(ChatFormatting.RED));
                lines.add(Component.translatable(ForgingMetallurgy.NextStep.REHEAT_FOR_QUENCH.translationKey())
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                ForgingMetallurgy.AlloyClass defCls = ForgingMetallurgy.AlloyClass.HIGH_CARBON_STEEL;
                lines.add(Component.translatable(ForgingMetallurgy.NextStep.HEAT_BILLET.translationKey(),
                        defCls.minForgeTempK(), defCls.sweetMinK()).withStyle(ChatFormatting.YELLOW));
            }
            return;
        }

        ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
        ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(fs);

        // Line 1: Real Alloy Phase & Top-3 Elemental Formula
        lines.add(Component.translatable("tooltip.earth_forging.alloy_header",
                Component.translatable(cls.translationKey()),
                ForgingMetallurgy.formatTopFormula(fs.alloyPermille())).withStyle(ChatFormatting.GOLD));

        // Line 2: Temperature & Alloy-specific Sweet-Spot
        int tempK = fs.temperatureK();
        boolean sweetSpot = cls.isSweetSpot(tempK);
        boolean overheat = cls.isOverheated(tempK);
        String tierKey = ForgingDisciplineMath.thermalTierKey(tempK);
        ChatFormatting tempColor = overheat
                ? ChatFormatting.RED
                : (sweetSpot ? ChatFormatting.GOLD : (tempK >= cls.minForgeTempK() ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        if (sweetSpot) {
            lines.add(Component.translatable("tooltip.earth_forging.state.temp_sweet_alloy",
                    tempK, cls.sweetMinK(), cls.sweetMaxK()).withStyle(ChatFormatting.GOLD));
        } else if (overheat) {
            lines.add(Component.translatable("tooltip.earth_forging.state.temp_overheat", tempK).withStyle(ChatFormatting.RED));
        } else {
            lines.add(Component.translatable("tooltip.earth_forging.state.temp",
                    tempK, Component.translatable("tooltip.earth_forging.thermal." + tierKey)).withStyle(tempColor));
        }

        // Line 3: Folds, Residual Stress, Tempered & Quench Medium
        Component quenchLabel = fs.quenched()
                ? Component.translatable("tooltip.earth_forging.medium." + fs.quenchMedium())
                : Component.translatable("tooltip.earth_forging.state.unquenched");
        lines.add(Component.translatable("tooltip.earth_forging.state.metallurgy",
                fs.foldingCount(), fs.structuralStress(), quenchLabel)
                .withStyle(fs.quenched() ? ChatFormatting.AQUA : ChatFormatting.GRAY));

        // Line 4: Spine / Edge / Tip Zone Balance
        if (fs.totalStrikes() > 0) {
            lines.add(Component.translatable("tooltip.earth_forging.zone_balance",
                    fs.spineStrikes(), fs.edgeStrikes(), fs.tipStrikes()).withStyle(ChatFormatting.DARK_AQUA));
        }

        // Line 5+: Combat Grade, Multiplier, Resonance & Brittleness
        if (showCombatMetrics) {
            int stressPercent = Math.min(100, Math.max(0, fs.structuralStress()));
            boolean honed = fs.tempered() || fs.edgeStrikes() >= 2;
            boolean balanced = fs.spineStrikes() >= 2 && fs.structuralStress() <= 60;
            ForgingAlloyCatalog.CraftGrade grade = ForgingAlloyCatalog.evaluateGrade(
                    fs.foldingCount(), fs.quenched(), stressPercent, honed, balanced);
            float mult = profile.damageMultiplier();
            ChatFormatting multColor = mult >= 1.20F ? ChatFormatting.GREEN : (mult >= 1.0F ? ChatFormatting.YELLOW : ChatFormatting.RED);
            lines.add(Component.translatable("tooltip.earth_forging.combat_grade_mult",
                    Component.translatable("tooltip.earth_forging.grade." + grade.name().toLowerCase(Locale.ROOT)),
                    String.format(Locale.ROOT, "%.2fx", mult)).withStyle(multColor));

            if (profile.hasResonance()) {
                lines.add(Component.translatable("tooltip.earth_forging.resonance." + profile.resonanceKey())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (fs.quenched()) {
                String bonusKey = quenchBonusTooltipKey(fs.quenchMedium());
                if (bonusKey != null) {
                    lines.add(Component.translatable(bonusKey).withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }

            if (profile.brittleChipChance() >= 0.12F) {
                lines.add(Component.translatable("tooltip.earth_forging.brittle_warning",
                        Math.round(profile.brittleChipChance() * 100.0F)).withStyle(ChatFormatting.RED));
            }
        }

        // Dynamic Next-Step Guidance Line so players always know the exact next workshop action!
        ForgingMetallurgy.NextStep step = ForgingMetallurgy.evaluateNextStep(fs, showCombatMetrics);
        String bestQuench = ForgingMetallurgy.recommendedQuenchMedium(cls);
        ChatFormatting stepColor = step == ForgingMetallurgy.NextStep.MASTERWORK_DONE
                ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
        if (step == ForgingMetallurgy.NextStep.QUENCH_NOW) {
            lines.add(Component.translatable(step.translationKey(),
                    Component.translatable("tooltip.earth_forging.medium." + bestQuench)).withStyle(ChatFormatting.AQUA));
        } else if (step == ForgingMetallurgy.NextStep.HEAT_BILLET) {
            lines.add(Component.translatable(step.translationKey(), cls.minForgeTempK(), cls.sweetMinK()).withStyle(stepColor));
        } else {
            lines.add(Component.translatable(step.translationKey()).withStyle(stepColor));
        }
    }

    private static String quenchBonusTooltipKey(String medium) {
        if (medium == null) return null;
        return switch (medium) {
            case "lava" -> "tooltip.earth_forging.quench_bonus.lava";
            case "holy_water" -> "tooltip.earth_forging.quench_bonus.holy_water";
            case "spirit_spring", "liquid_aether", "resonant_flux" -> "tooltip.earth_forging.quench_bonus.arcane";
            case "oil" -> "tooltip.earth_forging.quench_bonus.oil";
            case "brine" -> "tooltip.earth_forging.quench_bonus.brine";
            default -> null;
        };
    }
}
