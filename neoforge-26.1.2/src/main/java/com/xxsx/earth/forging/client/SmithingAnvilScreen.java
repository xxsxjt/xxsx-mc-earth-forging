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
 * Interactive TFC-inspired Smithing Anvil Minigame Screen (v0.9.0).
 *
 * <p>Upgraded with:</p>
 * <ul>
 *   <li>Live color-coded Status Banner inside the GUI explaining every blocker (cold / no hammer / missing additive)</li>
 *   <li>Actual Last-2-Moves History Strip right under the required Closing Rules</li>
 *   <li>Clear directional action buttons (← left negative / right positive →)</li>
 *   <li>Empty-slot hover tooltips for Workpiece, Additive, and Hammer slots</li>
 * </ul>
 */
public final class SmithingAnvilScreen extends AbstractContainerScreen<SmithingAnvilMenu> {
    private static final Identifier TEXTURE = EarthForging.id("textures/gui/smithing_anvil.png");

    private final Button[] planButtons = new Button[AnvilMinigameEngine.ForgePlan.values().length];
    private final Button[] actionButtons = new Button[AnvilMinigameEngine.HammerAction.values().length];
    private Button finishButton;
    private Button guideButton;
    private boolean showGuidePanel = false;

    public SmithingAnvilScreen(SmithingAnvilMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 236);
        this.inventoryLabelY = 144;
    }

    @Override
    protected void init() {
        super.init();
        AnvilMinigameEngine.ForgePlan[] plans = AnvilMinigameEngine.ForgePlan.values();
        int planX = this.leftPos + 36;
        int planY = this.topPos + 31;
        for (int i = 0; i < plans.length; i++) {
            final int idx = i;
            AnvilMinigameEngine.ForgePlan p = plans[i];
            int col = i % 4;
            int row = i / 4;
            this.planButtons[i] = this.addRenderableWidget(
                    Button.builder(Component.translatable(p.translationKey() + ".short"),
                                    btn -> sendButton(SmithingAnvilMenu.BTN_PLAN_BASE + idx))
                            .bounds(planX + col * 26, planY + row * 13, 26, 12)
                            .tooltip(Tooltip.create(Component.translatable(p.translationKey())))
                            .build()
            );
        }

        // 6 Hammer Action buttons arranged 2 rows x 3 cols at y=109, 126 (38px wide, compact < / > directional labels)
        AnvilMinigameEngine.HammerAction[] actions = AnvilMinigameEngine.HammerAction.values();
        for (int i = 0; i < actions.length; i++) {
            final int idx = i;
            AnvilMinigameEngine.HammerAction a = actions[i];
            int col = i % 3;
            int row = i / 3;
            int bx = this.leftPos + 8 + col * 39;
            int by = this.topPos + 109 + row * 17;
            String sign = a.delta() > 0 ? "+" + a.delta() : String.valueOf(a.delta());
            String absDelta = String.valueOf(Math.abs(a.delta()));
            String shortName = Component.translatable(a.translationKey() + ".short", "").getString().trim();
            String dirLabel = a.delta() < 0
                    ? "<" + shortName + absDelta
                    : shortName + absDelta + ">";
            Component tip = Component.translatable("gui.earth_forging.action.tooltip",
                    Component.translatable(a.translationKey()), sign, a.heatLossK(),
                    Component.translatable("gui.earth_forging.zone." + a.strikeZone().id()));
            this.actionButtons[i] = this.addRenderableWidget(
                    Button.builder(Component.literal(dirLabel), btn -> sendButton(SmithingAnvilMenu.BTN_ACTION_BASE + idx))
                            .bounds(bx, by, 38, 15)
                            .tooltip(Tooltip.create(tip))
                            .build()
            );
        }

        // Finish / Shape button on right side of action grid
        this.finishButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.earth_forging.finish"), btn -> sendButton(SmithingAnvilMenu.BTN_FINISH))
                        .bounds(this.leftPos + 126, this.topPos + 109, 42, 32)
                        .tooltip(Tooltip.create(Component.translatable("gui.earth_forging.finish.tip")))
                        .build()
        );

        this.guideButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.earth_forging.hearth.guide_btn"),
                                btn -> {
                                    this.showGuidePanel = !this.showGuidePanel;
                                    btn.setMessage(Component.translatable(this.showGuidePanel
                                            ? "gui.earth_forging.hearth.guide_btn_close"
                                            : "gui.earth_forging.hearth.guide_btn"));
                                })
                        .bounds(this.leftPos + 154, this.topPos + 2, 16, 16)
                        .tooltip(Tooltip.create(Component.translatable("gui.earth_forging.anvil.guide_btn.tip")))
                        .build()
        );
    }

    private void sendButton(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }

    private int resolveClientStatusCode() {
        ItemStack wp = this.menu.getWorkpiece();
        if (wp.isEmpty()) return SmithingAnvilMenu.STATUS_NO_WORKPIECE;
        boolean hasHammer = this.menu.hasHammerAvailable(this.minecraft != null ? this.minecraft.player : null);
        if (!hasHammer) return SmithingAnvilMenu.STATUS_NO_HAMMER;
        return this.menu.statusCode();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        int status = resolveClientStatusCode();
        AnvilMinigameEngine.ForgePlan active = this.menu.activePlan();
        for (int i = 0; i < this.planButtons.length; i++) {
            this.planButtons[i].active = i != active.ordinal();
        }
        boolean canStrike = status == SmithingAnvilMenu.STATUS_WORKING
                || status == SmithingAnvilMenu.STATUS_READY_GOOD
                || status == SmithingAnvilMenu.STATUS_READY_PERFECT
                || status == SmithingAnvilMenu.STATUS_JUST_FINISHED;
        for (Button b : this.actionButtons) {
            b.active = canStrike;
        }
        boolean ready = status == SmithingAnvilMenu.STATUS_READY_PERFECT || status == SmithingAnvilMenu.STATUS_READY_GOOD;
        this.finishButton.active = ready;
        if (status == SmithingAnvilMenu.STATUS_READY_PERFECT) {
            this.finishButton.setMessage(Component.translatable("gui.earth_forging.finish_perfect"));
        } else if (status == SmithingAnvilMenu.STATUS_READY_GOOD) {
            this.finishButton.setMessage(Component.translatable("gui.earth_forging.finish_good"));
        } else {
            this.finishButton.setMessage(Component.translatable("gui.earth_forging.finish"));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F,
                this.imageWidth, this.imageHeight, 256, 256);

        int x = this.leftPos;
        int y = this.topPos;
        AnvilMinigameEngine.ForgePlan plan = this.menu.activePlan();
        ForgingMetallurgy.AlloyClass cls = this.menu.alloyClass();
        int status = resolveClientStatusCode();

        // 0. Live Status Banner (x=8..168, y=17..28)
        int bannerBg = switch (status) {
            case SmithingAnvilMenu.STATUS_READY_PERFECT -> 0xFF8C6200;
            case SmithingAnvilMenu.STATUS_READY_GOOD, SmithingAnvilMenu.STATUS_JUST_FINISHED -> 0xFF2D6A35;
            case SmithingAnvilMenu.STATUS_WORKING, SmithingAnvilMenu.STATUS_NO_WORKPIECE -> 0xFF37474F;
            default -> 0xFF8C2D19;
        };
        g.fill(x + 8, y + 17, x + 168, y + 28, bannerBg);

        // 1. Alloy-specific Temperature Bar (x=37..139, y=58..63)
        int tempBarX = x + 37;
        int tempBarY = y + 58;
        int tempBarW = 102;
        int tempBarH = 5;
        g.fill(tempBarX, tempBarY, tempBarX + tempBarW, tempBarY + tempBarH, 0xFF2B2B2B);
        int sweetX0 = tempBarX + mapRange(cls.sweetMinK(), 293, 1750, tempBarW);
        int sweetX1 = tempBarX + mapRange(cls.sweetMaxK(), 293, 1750, tempBarW);
        g.fill(sweetX0, tempBarY + 1, Math.max(sweetX0 + 2, sweetX1), tempBarY + tempBarH - 1, 0xFF4C8C38);
        int tempK = this.menu.tempK();
        int fillW = mapRange(tempK, 293, 1750, tempBarW);
        int tempColor = cls.isOverheated(tempK) ? 0xFFE84232
                : (cls.isSweetSpot(tempK) ? 0xFFF5C242 : (tempK >= cls.minForgeTempK() ? 0xFFE67E22 : 0xFF7B8794));
        if (fillW > 0) {
            g.fill(tempBarX + 1, tempBarY + 2, tempBarX + Math.min(tempBarW - 1, fillW), tempBarY + tempBarH - 2, tempColor);
        }

        // 2. Main 0..100 Forging Scale Bar (x=12..164, y=73..84)
        int barX = x + 12;
        int barY = y + 73;
        int barW = 152;
        int barH = 11;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xFF373737);
        g.fill(barX, barY, barX + barW, barY + barH, 0xFF1E1E1E);

        int dynCenter = this.menu.targetCenter();
        int dynMin = Math.max(0, dynCenter - plan.tolerance());
        int dynMax = Math.min(100, dynCenter + plan.tolerance());
        int winX0 = barX + (dynMin * barW) / 100;
        int winX1 = barX + (dynMax * barW) / 100;
        g.fill(winX0, barY + 1, Math.max(winX0 + 3, winX1), barY + barH - 1, 0xFF3FA34D);

        int centerX = barX + (dynCenter * barW) / 100;
        g.fill(centerX, barY, centerX + 1, barY + barH, 0xFFD9FF8C);

        int cur = Math.max(0, Math.min(100, this.menu.cursor()));
        int curX = barX + (cur * (barW - 3)) / 100;
        AnvilMinigameEngine.FinishQuality qual = this.menu.finishQuality();
        int needleColor = qual == AnvilMinigameEngine.FinishQuality.PERFECT ? 0xFFFFD84D
                : (qual == AnvilMinigameEngine.FinishQuality.GOOD ? 0xFF7CF27C : 0xFFE6533C);
        g.fill(curX, barY - 2, curX + 3, barY + barH + 2, needleColor);

        // 3. Closing Rule Match Indicators (y=87..96)
        int ruleY = y + 87;
        boolean match1 = this.menu.lastMove1() == plan.secondLastRule().ordinal();
        boolean match0 = this.menu.lastMove0() == plan.lastRule().ordinal();
        g.fill(x + 12, ruleY, x + 86, ruleY + 9, match1 ? 0xFF2D6A35 : 0xFF3B3B3B);
        g.fill(x + 90, ruleY, x + 164, ruleY + 9, match0 ? 0xFF2D6A35 : 0xFF3B3B3B);

        // 4. Actual Last-2-Moves History Strip (y=98..106)
        g.fill(x + 12, y + 97, x + 164, y + 107, 0xFF262626);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(this.font, this.title, 8, 6, 0xFF404040, false);

        AnvilMinigameEngine.ForgePlan plan = this.menu.activePlan();
        ForgingMetallurgy.AlloyClass cls = this.menu.alloyClass();
        ItemStack wp = this.menu.getWorkpiece();

        // Live Status Banner text (y=19)
        Component bannerText = statusBannerText(resolveClientStatusCode(), cls);
        String clippedBanner = this.font.plainSubstrByWidth(bannerText.getString(), 154);
        g.text(this.font, clippedBanner, 11, 19, 0xFFFFFFFF, false);

        // Alloy & Temperature readout
        String tempStr = this.menu.tempK() + "K";
        Component alloyComp = wp.isEmpty()
                ? Component.translatable("gui.earth_forging.empty_anvil")
                : Component.translatable(cls.translationKey());
        g.text(this.font, this.font.plainSubstrByWidth(alloyComp.getString(), 102), 37, 64, 0xFF3F3F3F, false);
        g.text(this.font, tempStr, 142, 58, cls.isSweetSpot(this.menu.tempK()) ? 0xFF9C5B00 : 0xFF404040, false);

        // Closing Rule badges (y=88)
        boolean match1 = this.menu.lastMove1() == plan.secondLastRule().ordinal();
        boolean match0 = this.menu.lastMove0() == plan.lastRule().ordinal();
        Component r1 = Component.translatable("gui.earth_forging.rule_prev",
                Component.translatable(plan.secondLastRule().translationKey() + ".short", "")
                        .getString() + (match1 ? "✓" : ""));
        Component r0 = Component.translatable("gui.earth_forging.rule_last",
                Component.translatable(plan.lastRule().translationKey() + ".short", "")
                        .getString() + (match0 ? "✓" : ""));
        g.text(this.font, r1, 15, 88, 0xFFFFFFFF, false);
        g.text(this.font, r0, 93, 88, 0xFFFFFFFF, false);

        // Actual Last-2-Moves History text (y=98)
        Component histText = formatHistoryLine(this.menu.lastMove1(), this.menu.lastMove0());
        g.text(this.font, histText, 15, 98, 0xFFCFD8DC, false);

        g.text(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFF404040, false);
    }

    private static Component formatHistoryLine(int m1, int m0) {
        if (m0 < 0) {
            return Component.translatable("gui.earth_forging.history_none");
        }
        String s0 = shortActionName(m0);
        if (m1 < 0) {
            return Component.translatable("gui.earth_forging.history_one", s0);
        }
        return Component.translatable("gui.earth_forging.history_two", shortActionName(m1), s0);
    }

    private static String shortActionName(int ord) {
        AnvilMinigameEngine.HammerAction[] vals = AnvilMinigameEngine.HammerAction.values();
        if (ord < 0 || ord >= vals.length) return "--";
        return Component.translatable(vals[ord].translationKey() + ".short", "").getString().trim();
    }

    private static Component statusBannerText(int code, ForgingMetallurgy.AlloyClass cls) {
        return switch (code) {
            case SmithingAnvilMenu.STATUS_NO_WORKPIECE -> Component.translatable("gui.earth_forging.status.no_workpiece");
            case SmithingAnvilMenu.STATUS_NO_HAMMER -> Component.translatable("gui.earth_forging.status.no_hammer");
            case SmithingAnvilMenu.STATUS_TOO_COLD -> Component.translatable("gui.earth_forging.status.too_cold", cls.minForgeTempK());
            case SmithingAnvilMenu.STATUS_NEED_BILLET -> Component.translatable("gui.earth_forging.status.need_billet");
            case SmithingAnvilMenu.STATUS_NEED_ADDITIVE -> Component.translatable("gui.earth_forging.status.need_additive");
            case SmithingAnvilMenu.STATUS_NEED_WEAPON -> Component.translatable("gui.earth_forging.status.need_weapon");
            case SmithingAnvilMenu.STATUS_NEED_POMMEL -> Component.translatable("gui.earth_forging.status.need_pommel");
            case SmithingAnvilMenu.STATUS_NEED_QUENCH -> Component.translatable("gui.earth_forging.status.need_quench");
            case SmithingAnvilMenu.STATUS_READY_PERFECT -> Component.translatable("gui.earth_forging.status.ready_perfect");
            case SmithingAnvilMenu.STATUS_READY_GOOD -> Component.translatable("gui.earth_forging.status.ready_good");
            case SmithingAnvilMenu.STATUS_JUST_FINISHED -> Component.translatable("gui.earth_forging.status.just_finished");
            default -> Component.translatable("gui.earth_forging.status.working");
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (this.showGuidePanel) {
            renderAnvilGuidePanel(g);
            return;
        }

        // Hover tooltip over temperature bar showing exact alloy sweet spot & formula
        int tbX = this.leftPos + 37;
        int tbY = this.topPos + 58;
        if (mouseX >= tbX && mouseX <= tbX + 102 && mouseY >= tbY && mouseY <= tbY + 13) {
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
            return;
        }

        // Empty slot hover tooltips so players know what each slot accepts
        if (this.hoveredSlot != null && !this.hoveredSlot.hasItem()) {
            int idx = this.hoveredSlot.index;
            if (idx == 0) {
                g.setComponentTooltipForNextFrame(this.font,
                        List.of(Component.translatable("gui.earth_forging.anvil.slot_workpiece_tip").withStyle(ChatFormatting.GOLD)),
                        mouseX, mouseY);
            } else if (idx == 1) {
                g.setComponentTooltipForNextFrame(this.font,
                        List.of(Component.translatable("gui.earth_forging.anvil.slot_additive_tip").withStyle(ChatFormatting.AQUA)),
                        mouseX, mouseY);
            } else if (idx == 2) {
                g.setComponentTooltipForNextFrame(this.font,
                        List.of(Component.translatable("gui.earth_forging.anvil.slot_hammer_tip").withStyle(ChatFormatting.YELLOW)),
                        mouseX, mouseY);
            }
        }
    }

    private void renderAnvilGuidePanel(GuiGraphicsExtractor g) {
        int px = this.leftPos + this.imageWidth + 4;
        int panelW = 164;
        if (px + panelW > this.width - 4) {
            px = Math.max(4, this.leftPos - panelW - 4);
        }
        int py = this.topPos + 2;
        int panelH = 162;
        g.fill(px - 1, py - 1, px + panelW + 1, py + panelH + 1, 0xFF8B6F47);
        g.fill(px, py, px + panelW, py + panelH, 0xEE181A1E);
        g.fill(px, py, px + panelW, py + 14, 0xFF2B2218);
        int ty = py + 3;
        g.text(this.font, Component.translatable("gui.earth_forging.anvil.guide.title"), px + 5, ty, 0xFFFFD866, false);
        ty += 16;
        String[] stepKeys = {
                "gui.earth_forging.anvil.guide.s1",
                "gui.earth_forging.anvil.guide.s2",
                "gui.earth_forging.anvil.guide.s3",
                "gui.earth_forging.anvil.guide.s4",
                "gui.earth_forging.anvil.guide.s5",
                "gui.earth_forging.anvil.guide.s6"
        };
        for (String k : stepKeys) {
            String s = this.font.plainSubstrByWidth(Component.translatable(k).getString(), panelW - 10);
            g.text(this.font, s, px + 5, ty, 0xFFE6E6E6, false);
            ty += 12;
        }
        ty += 4;
        g.text(this.font, Component.translatable("gui.earth_forging.anvil.guide.actions_hdr"), px + 5, ty, 0xFF9BE7FF, false);
        ty += 12;
        String[] actKeys = {
                "gui.earth_forging.anvil.guide.act_left",
                "gui.earth_forging.anvil.guide.act_right",
                "gui.earth_forging.anvil.guide.tip_quench"
        };
        for (String k : actKeys) {
            String s = this.font.plainSubstrByWidth(Component.translatable(k).getString(), panelW - 10);
            g.text(this.font, s, px + 5, ty, 0xFF7CE8A0, false);
            ty += 12;
        }
    }

    private static int mapRange(int value, int min, int max, int width) {
        if (value <= min) return 0;
        if (value >= max) return width;
        return Math.round(((value - min) / (float) (max - min)) * width);
    }
}
