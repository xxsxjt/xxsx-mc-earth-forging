package com.xxsx.earth.forging.client;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.forging.AnvilMinigameEngine;
import com.xxsx.earth.forging.EarthForging;
import com.xxsx.earth.forging.ForgingMetallurgy;
import com.xxsx.earth.forging.SmithingAnvilMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Authentic Vanilla-Mojang stone-bevel interactive Smithing Anvil GUI (176x222).
 *
 * <p>Displays live 0..100 forging scale, green target window, alloy-specific sweet-spot
 * temperature bar, closing technique rules, last-3-move indicator, 5 selectable plans,
 * and 6 tactile hammer techniques.</p>
 */
public final class SmithingAnvilScreen extends AbstractContainerScreen<SmithingAnvilMenu> {

    private static final Identifier TEXTURE = EarthForging.id("textures/gui/smithing_anvil.png");

    private Button[] planButtons;
    private Button[] actionButtons;
    private Button finishButton;

    public SmithingAnvilScreen(SmithingAnvilMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 222);
        this.inventoryLabelY = 128;
    }

    @Override
    protected void init() {
        super.init();
        AnvilMinigameEngine.ForgePlan[] plans = AnvilMinigameEngine.ForgePlan.values();
        this.planButtons = new Button[plans.length];
        // 5 compact plan tabs across top-middle (x=37..137, 2 rows or 5 neat tabs)
        int[] px = {37, 71, 105, 37, 88};
        int[] py = {17, 17, 17, 32, 32};
        int[] pw = {32, 32, 34, 49, 51};
        for (int i = 0; i < plans.length; i++) {
            final int idx = i;
            AnvilMinigameEngine.ForgePlan p = plans[i];
            Component label = Component.translatable(p.translationKey() + ".short");
            Component tip = Component.translatable(p.translationKey() + ".tip",
                    p.targetMin(), p.targetMax(),
                    Component.translatable(p.secondLastRule().translationKey()),
                    Component.translatable(p.lastRule().translationKey()));
            this.planButtons[i] = this.addRenderableWidget(
                    Button.builder(label, btn -> sendButton(SmithingAnvilMenu.BTN_PLAN_BASE + idx))
                            .bounds(this.leftPos + px[i], this.topPos + py[i], pw[i], 13)
                            .tooltip(Tooltip.create(tip))
                            .build()
            );
        }

        // 6 Hammer Action buttons (2 rows x 3 cols: Left-shift on row 1, Right-shift on row 2)
        AnvilMinigameEngine.HammerAction[] actions = AnvilMinigameEngine.HammerAction.values();
        this.actionButtons = new Button[actions.length];
        for (int i = 0; i < actions.length; i++) {
            final int idx = i;
            AnvilMinigameEngine.HammerAction a = actions[i];
            int row = i / 3;
            int col = i % 3;
            int bx = this.leftPos + 8 + col * 39;
            int by = this.topPos + 92 + row * 17;
            String sign = a.delta() > 0 ? "+" + a.delta() : String.valueOf(a.delta());
            Component label = Component.translatable(a.translationKey() + ".short", sign);
            Component tip = Component.translatable("gui.earth_forging.action.tooltip",
                    Component.translatable(a.translationKey()), sign, a.heatLossK(),
                    Component.translatable("gui.earth_forging.zone." + a.strikeZone().id()));
            this.actionButtons[i] = this.addRenderableWidget(
                    Button.builder(label, btn -> sendButton(SmithingAnvilMenu.BTN_ACTION_BASE + idx))
                            .bounds(bx, by, 37, 15)
                            .tooltip(Tooltip.create(tip))
                            .build()
            );
        }

        // Finish / Shape button on right side of action grid
        this.finishButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.earth_forging.finish"), btn -> sendButton(SmithingAnvilMenu.BTN_FINISH))
                        .bounds(this.leftPos + 127, this.topPos + 92, 41, 32)
                        .tooltip(Tooltip.create(Component.translatable("gui.earth_forging.finish.tip")))
                        .build()
        );
    }

    private void sendButton(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ItemStack wp = this.menu.getWorkpiece();
        boolean hasWp = !wp.isEmpty();
        boolean hasHammer = this.menu.hasHammerAvailable(this.minecraft != null ? this.minecraft.player : null);
        AnvilMinigameEngine.ForgePlan active = this.menu.activePlan();
        for (int i = 0; i < this.planButtons.length; i++) {
            this.planButtons[i].active = i != active.ordinal();
        }
        for (Button b : this.actionButtons) {
            b.active = hasWp && hasHammer;
        }
        this.finishButton.active = hasWp && this.menu.finishQuality() != AnvilMinigameEngine.FinishQuality.NOT_READY;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F,
                this.imageWidth, this.imageHeight, 256, 256);

        int x = this.leftPos;
        int y = this.topPos;
        AnvilMinigameEngine.ForgePlan plan = this.menu.activePlan();
        ForgingMetallurgy.AlloyClass cls = this.menu.alloyClass();

        // 1. Alloy-specific Temperature Bar (x=145..161, y=44..84 vertical or horizontal strip at y=50..57)
        int tempBarX = x + 37;
        int tempBarY = y + 48;
        int tempBarW = 102;
        int tempBarH = 7;
        g.fill(tempBarX, tempBarY, tempBarX + tempBarW, tempBarY + tempBarH, 0xFF2B2B2B);
        // Sweet-spot band in golden-green
        int sweetX0 = tempBarX + mapRange(cls.sweetMinK(), 293, 1750, tempBarW);
        int sweetX1 = tempBarX + mapRange(cls.sweetMaxK(), 293, 1750, tempBarW);
        g.fill(sweetX0, tempBarY + 1, Math.max(sweetX0 + 2, sweetX1), tempBarY + tempBarH - 1, 0xFF4C8C38);
        // Live temperature fill
        int tempK = this.menu.tempK();
        int fillW = mapRange(tempK, 293, 1750, tempBarW);
        int tempColor = cls.isOverheated(tempK) ? 0xFFE84232
                : (cls.isSweetSpot(tempK) ? 0xFFF5C242 : (tempK >= cls.minForgeTempK() ? 0xFFE67E22 : 0xFF7B8794));
        if (fillW > 0) {
            g.fill(tempBarX + 1, tempBarY + 2, tempBarX + Math.min(tempBarW - 1, fillW), tempBarY + tempBarH - 2, tempColor);
        }

        // 2. Main 0..100 Forging Scale Bar (x=12..164, y=68..79)
        int barX = x + 12;
        int barY = y + 68;
        int barW = 152;
        int barH = 11;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xFF373737);
        g.fill(barX, barY, barX + barW, barY + barH, 0xFF1E1E1E);

        // Green target window
        int winX0 = barX + (plan.targetMin() * barW) / 100;
        int winX1 = barX + (plan.targetMax() * barW) / 100;
        g.fill(winX0, barY + 1, Math.max(winX0 + 3, winX1), barY + barH - 1, 0xFF3FA34D);
        // Exact center tick
        int centerX = barX + (plan.targetCenter() * barW) / 100;
        g.fill(centerX, barY, centerX + 1, barY + barH, 0xFFD9FF8C);

        // Live cursor needle
        int cur = Math.max(0, Math.min(100, this.menu.cursor()));
        int curX = barX + (cur * (barW - 3)) / 100;
        AnvilMinigameEngine.FinishQuality qual = this.menu.finishQuality();
        int needleColor = qual == AnvilMinigameEngine.FinishQuality.PERFECT ? 0xFFFFD84D
                : (qual == AnvilMinigameEngine.FinishQuality.GOOD ? 0xFF7CF27C : 0xFFE6533C);
        g.fill(curX, barY - 2, curX + 3, barY + barH + 2, needleColor);

        // 3. Closing Rule & Last-2-Move Match Indicators (y=81..89)
        int ruleY = y + 81;
        boolean match1 = this.menu.lastMove1() == plan.secondLastRule().ordinal();
        boolean match0 = this.menu.lastMove0() == plan.lastRule().ordinal();
        g.fill(x + 12, ruleY, x + 86, ruleY + 9, match1 ? 0xFF2D6A35 : 0xFF3B3B3B);
        g.fill(x + 90, ruleY, x + 164, ruleY + 9, match0 ? 0xFF2D6A35 : 0xFF3B3B3B);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(this.font, this.title, 8, 6, 0xFF404040, false);

        AnvilMinigameEngine.ForgePlan plan = this.menu.activePlan();
        ForgingMetallurgy.AlloyClass cls = this.menu.alloyClass();
        ItemStack wp = this.menu.getWorkpiece();

        // Compact alloy + temp readout
        String tempStr = this.menu.tempK() + "K";
        Component alloyComp = wp.isEmpty()
                ? Component.translatable("gui.earth_forging.empty_anvil")
                : Component.translatable(cls.translationKey());
        g.text(this.font, alloyComp, 37, 57, 0xFF3F3F3F, false);
        g.text(this.font, tempStr, 141, 48, cls.isSweetSpot(this.menu.tempK()) ? 0xFF9C5B00 : 0xFF404040, false);

        // Closing rule badges inside the two boxes at y=81
        Component r1 = Component.translatable("gui.earth_forging.rule_prev",
                Component.translatable(plan.secondLastRule().translationKey() + ".short", ""));
        Component r0 = Component.translatable("gui.earth_forging.rule_last",
                Component.translatable(plan.lastRule().translationKey() + ".short", ""));
        g.text(this.font, r1, 15, 82, 0xFFFFFFFF, false);
        g.text(this.font, r0, 93, 82, 0xFFFFFFFF, false);

        g.text(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFF404040, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        // Hover tooltip over temperature bar showing exact alloy sweet spot & formula
        int tbX = this.leftPos + 37;
        int tbY = this.topPos + 48;
        if (mouseX >= tbX && mouseX <= tbX + 102 && mouseY >= tbY && mouseY <= tbY + 14) {
            ForgingMetallurgy.AlloyClass cls = this.menu.alloyClass();
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("tooltip.earth_forging.alloy_phase",
                    Component.translatable(cls.translationKey())).withStyle(ChatFormatting.GOLD));
            ItemStack wp = this.menu.getWorkpiece();
            ForgingState fs = wp.isEmpty() ? null : wp.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs != null) {
                lines.add(Component.translatable("tooltip.earth_forging.alloy_formula",
                        ForgingMetallurgy.formatTopFormula(fs.alloyPermille())).withStyle(ChatFormatting.AQUA));
            }
            lines.add(Component.translatable("tooltip.earth_forging.alloy_window",
                    cls.minForgeTempK(), cls.sweetMinK(), cls.sweetMaxK()).withStyle(ChatFormatting.YELLOW));
            g.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        }
    }

    private static int mapRange(int value, int min, int max, int width) {
        if (value <= min) return 0;
        if (value >= max) return width;
        return Math.round(((value - min) / (float) (max - min)) * width);
    }
}
