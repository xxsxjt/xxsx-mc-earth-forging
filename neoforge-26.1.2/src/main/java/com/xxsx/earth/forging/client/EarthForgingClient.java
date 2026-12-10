package com.xxsx.earth.forging.client;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.forging.EarthForging;
import com.xxsx.earth.forging.ForgingBlockEntities;
import com.xxsx.earth.forging.ForgingDisciplineMath;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-side 3D BlockEntityRenderer registration and rich physical metallurgy tooltips for Earth: Forging v0.5.0.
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
        if (stack.is(EarthForging.FORGE_HEARTH_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.forge_hearth").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.QUENCH_TROUGH_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.quench_trough").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.SMITHING_ANVIL_STATION_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.smithing_anvil_station").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.GRINDSTONE_WHEEL_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.grindstone_wheel").withStyle(ChatFormatting.GREEN));
        } else if (stack.is(EarthForging.FORGING_HAMMER.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.forging_hammer").withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(EarthForging.SMITHING_TONGS.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.smithing_tongs").withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(EarthForging.WHETSTONE.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.whetstone").withStyle(ChatFormatting.GREEN));
        } else if (stack.is(EarthForging.ALLOY_BILLET.get()) || stack.is(EarthForging.DAMASCUS_BILLET.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.alloy_billet").withStyle(ChatFormatting.GRAY));
        } else if (stack.is(EarthForging.BELLOWS_BLOCK_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.bellows").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.DAMASCUS_LONGSWORD.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.damascus_longsword").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.DAMASCUS_WAR_PICK.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.damascus_war_pick").withStyle(ChatFormatting.AQUA));
            appendWorkpieceMetrics(stack, lines, false);
        } else if (stack.is(EarthForging.DAMASCUS_LONGSWORD.get()) || stack.is(EarthForging.DAMASCUS_WAR_PICK.get())) {
            appendWorkpieceMetrics(stack, lines, true);
        }
    }

    private static void appendWorkpieceMetrics(ItemStack stack, List<Component> lines, boolean isWeapon) {
        ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
        if (fs == null) {
            if (isWeapon) {
                lines.add(Component.translatable("tooltip.earth_forging.combat_multiplier", "0.85x")
                        .withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        String tier = ForgingDisciplineMath.thermalTierKey(fs.temperatureK());
        ChatFormatting tempColor = switch (tier) {
            case "white_hot" -> ChatFormatting.WHITE;
            case "forging_hot" -> ChatFormatting.RED;
            case "red_hot" -> ChatFormatting.GOLD;
            case "warm" -> ChatFormatting.YELLOW;
            default -> ChatFormatting.AQUA;
        };
        lines.add(Component.translatable(
                "tooltip.earth_forging.state.temp",
                fs.temperatureK(),
                Component.translatable("tooltip.earth_forging.thermal." + tier)
        ).withStyle(tempColor));

        lines.add(Component.translatable(
                "tooltip.earth_forging.state.metallurgy",
                fs.foldingCount(),
                fs.structuralStress(),
                Component.translatable(fs.quenched()
                        ? "msg.earth_core.forge.medium." + fs.quenchMedium()
                        : "tooltip.earth_forging.state.unquenched")
        ).withStyle(fs.quenched() ? ChatFormatting.AQUA : ChatFormatting.YELLOW));

        if (isWeapon) {
            float mult = ForgingDisciplineMath.computeDamascusDamageMultiplier(fs);
            ChatFormatting multColor = mult >= 1.15F ? ChatFormatting.GREEN
                    : (mult >= 1.0F ? ChatFormatting.GOLD : ChatFormatting.RED);
            lines.add(Component.translatable(
                    "tooltip.earth_forging.combat_multiplier",
                    String.format("%.2fx", mult)
            ).withStyle(multColor));
        }
    }
}
