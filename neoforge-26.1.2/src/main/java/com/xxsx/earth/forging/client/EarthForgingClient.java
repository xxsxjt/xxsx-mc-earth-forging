package com.xxsx.earth.forging.client;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.forging.EarthForging;
import com.xxsx.earth.forging.ForgingAlloyCatalog;
import com.xxsx.earth.forging.ForgingBlockEntities;
import com.xxsx.earth.forging.ForgingDisciplineMath;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-only hooks for Earth: Forging.
 * Registers all 4 physical workshop BlockEntityRenderers and provides complete metallurgy & usage tooltips
 * for every workshop station, tool, billet, Damascus weapon, and Vanilla forged blade.
 */
public final class EarthForgingClient {
    private EarthForgingClient() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(EarthForgingClient::registerBlockEntityRenderers);
        NeoForge.EVENT_BUS.addListener(EarthForgingClient::onItemTooltip);
    }

    private static void registerBlockEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ForgingBlockEntities.FORGE_HEARTH_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ForgingBlockEntities.SMITHING_ANVIL_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ForgingBlockEntities.QUENCH_TROUGH_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ForgingBlockEntities.GRINDSTONE_WHEEL_BE.get(), ForgingWorkshopBlockEntityRenderer::new);
    }

    private static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();

        // 1. Station & Tool Usage Tooltips (clear, non-overlapping)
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
        }

        // 2. Dynamic Physical Metallurgy Telemetry (works for ALL billets, Damascus weapons, AND Vanilla forged weapons!)
        boolean isDamascusWeapon = stack.is(EarthForging.DAMASCUS_LONGSWORD.get())
                || stack.is(EarthForging.DAMASCUS_WAR_PICK.get());
        ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
        if (fs != null || isDamascusWeapon) {
            appendWorkpieceMetrics(fs, lines, isDamascusWeapon || (fs != null && fs.quenched() && stack.isDamageableItem()));
        }
    }

    private static void appendWorkpieceMetrics(ForgingState fs, List<Component> lines, boolean showCombatMetrics) {
        if (fs == null) {
            if (showCombatMetrics) {
                float mult = ForgingDisciplineMath.computeDamascusDamageMultiplier(null);
                lines.add(Component.translatable("tooltip.earth_forging.state.unquenched").withStyle(ChatFormatting.RED));
                lines.add(Component.translatable("tooltip.earth_forging.combat_multiplier",
                        String.format(Locale.ROOT, "%.2fx", mult)).withStyle(ChatFormatting.RED));
            }
            return;
        }

        // Line A: Temperature + Thermal Zone
        int tempK = fs.temperatureK();
        boolean sweetSpot = tempK >= 1120 && tempK <= 1420;
        boolean overheat = tempK >= 1550;
        String tierKey = ForgingDisciplineMath.thermalTierKey(tempK);
        ChatFormatting tempColor = overheat
                ? ChatFormatting.RED
                : (sweetSpot ? ChatFormatting.GOLD : (tempK >= 900 ? ChatFormatting.YELLOW : (tempK >= 500 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY)));
        if (sweetSpot) {
            lines.add(Component.translatable("tooltip.earth_forging.state.temp_sweet", tempK).withStyle(ChatFormatting.GOLD));
        } else if (overheat) {
            lines.add(Component.translatable("tooltip.earth_forging.state.temp_overheat", tempK).withStyle(ChatFormatting.RED));
        } else {
            lines.add(Component.translatable("tooltip.earth_forging.state.temp",
                    tempK, Component.translatable("tooltip.earth_forging.thermal." + tierKey)).withStyle(tempColor));
        }

        // Line B: Folds, Residual Stress, and Quench Medium
        Component quenchLabel = fs.quenched()
                ? Component.translatable("tooltip.earth_forging.medium." + fs.quenchMedium())
                : Component.translatable("tooltip.earth_forging.state.unquenched");
        lines.add(Component.translatable("tooltip.earth_forging.state.metallurgy",
                fs.foldingCount(), fs.structuralStress(), quenchLabel)
                .withStyle(fs.quenched() ? ChatFormatting.AQUA : ChatFormatting.GRAY));

        // Line C: Craftsmanship Grade + Combat Damage Multiplier + Quench Medium Combat Effect
        if (showCombatMetrics) {
            int stressPercent = Math.min(100, Math.max(0, fs.structuralStress() / 4));
            boolean honed = fs.tempered() || fs.edgeStrikes() >= 2;
            boolean balanced = fs.spineStrikes() >= 2 && fs.structuralStress() <= 80;
            ForgingAlloyCatalog.CraftGrade grade = ForgingAlloyCatalog.evaluateGrade(
                    fs.foldingCount(), fs.quenched(), stressPercent, honed, balanced);
            float mult = ForgingDisciplineMath.computeDamascusDamageMultiplier(fs);
            ChatFormatting multColor = mult >= 1.15F ? ChatFormatting.GREEN : (mult >= 1.0F ? ChatFormatting.YELLOW : ChatFormatting.RED);
            lines.add(Component.translatable("tooltip.earth_forging.combat_grade_mult",
                    Component.translatable("tooltip.earth_forging.grade." + grade.name().toLowerCase(Locale.ROOT)),
                    String.format(Locale.ROOT, "%.2fx", mult)).withStyle(multColor));

            if (fs.quenched()) {
                String bonusKey = quenchBonusTooltipKey(fs.quenchMedium());
                if (bonusKey != null) {
                    lines.add(Component.translatable(bonusKey).withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }
        }
    }

    private static String quenchBonusTooltipKey(String medium) {
        if ("lava".equals(medium)) return "tooltip.earth_forging.quench_bonus.lava";
        if ("holy_water".equals(medium)) return "tooltip.earth_forging.quench_bonus.holy_water";
        if ("spirit_spring".equals(medium) || "liquid_aether".equals(medium) || "resonant_flux".equals(medium)) {
            return "tooltip.earth_forging.quench_bonus.arcane";
        }
        return null;
    }
}
