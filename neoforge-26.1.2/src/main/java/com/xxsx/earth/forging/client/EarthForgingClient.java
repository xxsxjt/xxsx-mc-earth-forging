package com.xxsx.earth.forging.client;

import com.xxsx.earth.forging.EarthForging;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-side workshop usage tooltips for Earth: Forging blocks and tools.
 * Forged workpiece metrics tooltips are rendered centrally by {@code earth_core}.
 */
public final class EarthForgingClient {
    private EarthForgingClient() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EarthForgingClient::onItemTooltip);
    }

    private static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        if (stack.is(EarthForging.FORGE_HEARTH_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.forge_hearth").withStyle(ChatFormatting.GOLD));
        } else if (stack.is(EarthForging.QUENCH_TROUGH_ITEM.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.quench_trough").withStyle(ChatFormatting.AQUA));
        } else if (stack.is(EarthForging.FORGING_HAMMER.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.forging_hammer").withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(EarthForging.SMITHING_TONGS.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.smithing_tongs").withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(EarthForging.WHETSTONE.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.whetstone").withStyle(ChatFormatting.GREEN));
        } else if (stack.is(EarthForging.ALLOY_BILLET.get())) {
            lines.add(Component.translatable("tooltip.earth_forging.alloy_billet").withStyle(ChatFormatting.GRAY));
        }
    }
}
