package com.xxsx.earth.forging.client;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.forging.EarthForging;
import com.xxsx.earth.forging.ForgeHearthMenu;
import com.xxsx.earth.forging.ForgingBlockEntities;
import com.xxsx.earth.forging.ForgingDisciplineMath;
import com.xxsx.earth.forging.ForgingMetallurgy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
 * Interactive Forge Hearth & 6-Slot Crucible Metallurgy Screen (v0.9.0).
 *
 * <p>Eliminates blind crucible smelting and accidental >960 K over-tempering by showing:</p>
 * <ul>
 *   <li>Live 6-slot alloy composition preview (color swatch, Alloy Phase, top-3 formula)</li>
 *   <li>Explicit player-triggered [Start Melt] button — zero surprise auto-pour</li>
 *   <li>Dedicated Fuel slot that auto-ignites and sustains the hearth</li>
 *   <li>One-click [Temper Lock 560 K] toggle with cyan 450–660 K safe band on the temp gauge</li>
 *   <li>Plain-language live guidance banner inside the screen</li>
 * </ul>
 */
public final class ForgeHearthScreen extends AbstractContainerScreen<ForgeHearthMenu> {
    private static final Identifier TEXTURE = EarthForging.id("textures/gui/forge_hearth.png");

    private Button smeltButton;
    private Button temperButton;
    private Button guideButton;
    private boolean showCheatSheet = false;

    public ForgeHearthScreen(ForgeHearthMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 222);
        this.inventoryLabelY = 130;
    }

    @Override
    protected void init() {
        super.init();
        this.smeltButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.earth_forging.hearth.start_smelt"),
                                btn -> sendButton(ForgeHearthMenu.BTN_START_SMELT))
                        .bounds(this.leftPos + 102, this.topPos + 57, 66, 15)
                        .tooltip(Tooltip.create(Component.translatable("gui.earth_forging.hearth.start_smelt.tip")))
                        .build()
        );

        this.temperButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.earth_forging.hearth.temper_off"),
                                btn -> sendButton(ForgeHearthMenu.BTN_TOGGLE_TEMPER))
                        .bounds(this.leftPos + 12, this.topPos + 99, 76, 15)
                        .tooltip(Tooltip.create(Component.translatable("gui.earth_forging.hearth.temper_mode.tip",
                                ForgingBlockEntities.ForgeHearthBlockEntity.TEMPER_CAP_K)))
                        .build()
        );

        this.guideButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.earth_forging.hearth.guide_btn"),
                                btn -> {
                                    this.showCheatSheet = !this.showCheatSheet;
                                    btn.setMessage(Component.translatable(this.showCheatSheet
                                            ? "gui.earth_forging.hearth.guide_btn_close"
                                            : "gui.earth_forging.hearth.guide_btn"));
                                })
                        .bounds(this.leftPos + 154, this.topPos + 4, 16, 13)
                        .tooltip(Tooltip.create(Component.translatable("gui.earth_forging.hearth.guide_btn.tip")))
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
        boolean active = this.menu.isSmeltActive();
        boolean canStart = this.menu.hasCrucible()
                && this.menu.chargeCount() > 0
                && this.menu.heatLevel() >= 2
                && !this.menu.needsWhiteHeat()
                && !active;
        this.smeltButton.active = canStart;
        if (active) {
            this.smeltButton.setMessage(Component.translatable("gui.earth_forging.hearth.smelting_pct",
                    this.menu.smeltPercent()));
        } else {
            this.smeltButton.setMessage(Component.translatable("gui.earth_forging.hearth.start_smelt"));
        }

        this.temperButton.setMessage(Component.translatable(
                this.menu.isTemperMode()
                        ? "gui.earth_forging.hearth.temper_on"
                        : "gui.earth_forging.hearth.temper_off"));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F,
                this.imageWidth, this.imageHeight, 256, 256);

        int x = this.leftPos;
        int y = this.topPos;
        int heat = this.menu.heatLevel();
        ForgingMetallurgy.AlloyClass cls = this.menu.previewAlloyClass();

        // 1. Flame / Heat badge between Primary Grate (y=22) and Fuel Slot (y=54)
        int flameX = x + 17;
        int flameY = y + 40;
        g.fill(flameX, flameY, flameX + 14, flameY + 12, 0xFF262626);
        if (heat > 0) {
            int flameColor = heat >= 3 ? 0xFFFFF0A0 : (heat == 2 ? 0xFFFF9626 : 0xFFD94A1E);
            int flameH = Math.min(10, 3 + heat * 2 + (heat >= 3 ? 1 : 0));
            g.fill(flameX + 2, flameY + 11 - flameH, flameX + 12, flameY + 11, flameColor);
            g.fill(flameX + 4, flameY + 11 - Math.max(2, flameH - 2), flameX + 10, flameY + 11, 0xFFFFF5CC);
        }

        // 2. Live Alloy Preview Card (x=102..168, y=20..55)
        g.fill(x + 102, y + 20, x + 168, y + 55, 0xFF242424);
        g.fill(x + 103, y + 21, x + 167, y + 54, 0xFF333333);
        int swatchColor = (this.menu.chargeCount() > 0 || (!this.menu.getPrimary().isEmpty() && !this.menu.hasCrucible()))
                ? cls.baseTintArgb() : 0xFF555555;
        g.fill(x + 105, y + 23, x + 115, y + 33, 0xFF1A1A1A);
        g.fill(x + 106, y + 24, x + 114, y + 32, swatchColor);

        // Smelt Progress Bar inside Preview Card (x=105..165, y=47..52)
        int spX = x + 105;
        int spY = y + 47;
        int spW = 60;
        g.fill(spX, spY, spX + spW, spY + 5, 0xFF1A1A1A);
        int smeltFill = (this.menu.smeltPercent() * (spW - 2)) / 100;
        if (smeltFill > 0) {
            g.fill(spX + 1, spY + 1, spX + 1 + smeltFill, spY + 4, 0xFFFFAA22);
        }

        // 3. Workpiece Thermal Bar with Cyan 450-660K Temper Band & Alloy Sweet-Spot Band (x=12..164, y=86..95)
        int tbX = x + 12;
        int tbY = y + 86;
        int tbW = 152;
        int tbH = 9;
        g.fill(tbX - 1, tbY - 1, tbX + tbW + 1, tbY + tbH + 1, 0xFF3A3A3A);
        g.fill(tbX, tbY, tbX + tbW, tbY + tbH, 0xFF1E1E1E);

        // Cyan Safe Tempering Band (450..660 K)
        int tmpX0 = tbX + mapRange(450, 293, 1750, tbW);
        int tmpX1 = tbX + mapRange(660, 293, 1750, tbW);
        g.fill(tmpX0, tbY + 1, Math.max(tmpX0 + 2, tmpX1), tbY + tbH - 1, 0xFF2E86AB);

        // Gold-Green Alloy Sweet-Spot Band
        int swX0 = tbX + mapRange(cls.sweetMinK(), 293, 1750, tbW);
        int swX1 = tbX + mapRange(cls.sweetMaxK(), 293, 1750, tbW);
        g.fill(swX0, tbY + 1, Math.max(swX0 + 2, swX1), tbY + tbH - 1, 0xFF4C8C38);

        // Temper Cap Tick at 560 K when Temper Mode is active
        if (this.menu.isTemperMode()) {
            int capX = tbX + mapRange(ForgingBlockEntities.ForgeHearthBlockEntity.TEMPER_CAP_K, 293, 1750, tbW);
            g.fill(capX, tbY - 1, capX + 2, tbY + tbH + 1, 0xFF55E6FF);
        }

        // Live Workpiece Temperature Fill & Needle
        ItemStack primary = this.menu.getPrimary();
        if (!primary.isEmpty() && !this.menu.hasCrucible()) {
            int wpK = this.menu.workpieceTempK();
            int fillW = mapRange(wpK, 293, 1750, tbW);
            int tempColor = cls.isOverheated(wpK) ? 0xFFE84232
                    : (this.menu.isTemperMode() && wpK >= 450 && wpK <= 660 ? 0xFF5CE1E6
                    : (cls.isSweetSpot(wpK) ? 0xFFF5C242 : (wpK >= cls.minForgeTempK() ? 0xFFE67E22 : 0xFF9AA5B1)));
            if (fillW > 0) {
                g.fill(tbX + 1, tbY + 3, tbX + Math.min(tbW - 1, fillW), tbY + tbH - 3, tempColor);
            }
            int needleX = tbX + Math.max(0, Math.min(tbW - 2, fillW));
            g.fill(needleX, tbY - 1, needleX + 2, tbY + tbH + 1, 0xFFFFFFFF);
        }

        // 4. Full-Width Live Guidance Strip (x=10..166, y=116..127)
        GuidanceBanner banner = computeGuidanceBanner();
        g.fill(x + 10, y + 116, x + 166, y + 127, banner.bgColor);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(this.font, this.title, 8, 6, 0xFF404040, false);

        int heat = this.menu.heatLevel();
        int hearthK = ForgingDisciplineMath.hearthTemperatureK(heat);
        ForgingMetallurgy.AlloyClass cls = this.menu.previewAlloyClass();

        // Charge count caption under 3x2 crucible slots
        g.text(this.font, Component.translatable("gui.earth_forging.hearth.charges", this.menu.chargeCount(), 6),
                44, 60, 0xFF404040, false);

        // Live Alloy Preview Card text
        boolean crucibleActive = this.menu.hasCrucible() && this.menu.chargeCount() > 0;
        boolean hasPreview = crucibleActive || (!this.menu.getPrimary().isEmpty() && !this.menu.hasCrucible());
        Component alloyName = hasPreview
                ? Component.translatable(cls.translationKey())
                : Component.translatable("gui.earth_forging.hearth.no_charge");
        String clippedName = this.font.plainSubstrByWidth(alloyName.getString(), 49);
        g.text(this.font, clippedName, 117, 24, 0xFFF2E6D0, false);

        String formulaStr;
        if (crucibleActive) {
            Map<String, Integer> f = this.menu.computeClientPreviewFormula();
            formulaStr = this.font.plainSubstrByWidth(ForgingMetallurgy.formatTopFormula(f), 60);
        } else if (!this.menu.getPrimary().isEmpty() && !this.menu.hasCrucible()) {
            ForgingState fs = this.menu.getPrimary().get(EarthCoreComponents.FORGING_STATE.get());
            formulaStr = fs != null
                    ? this.font.plainSubstrByWidth(ForgingMetallurgy.formatTopFormula(fs.alloyPermille()), 60)
                    : "--";
        } else {
            formulaStr = "--";
        }
        g.text(this.font, formulaStr, 105, 36, 0xFF9BE7FF, false);

        // Hearth Heat + Fuel Seconds readout (y=75)
        Component heatText = heat > 0
                ? Component.translatable("gui.earth_forging.hearth.heat_readout", heat, hearthK)
                : Component.translatable("gui.earth_forging.hearth.heat_cold");
        g.text(this.font, heatText, 12, 75, heat >= 3 ? 0xFFA8201A : (heat >= 2 ? 0xFF9C5B00 : 0xFF404040), false);
        int bellowsSec = this.menu.bellowsSeconds();
        Component rightStatus = bellowsSec > 0
                ? Component.translatable("gui.earth_forging.hearth.bellows_sec", bellowsSec)
                : Component.translatable("gui.earth_forging.hearth.fuel_sec", this.menu.fuelSeconds());
        int rightW = this.font.width(rightStatus);
        g.text(this.font, rightStatus, 164 - rightW, 75, bellowsSec > 0 ? 0xFF007799 : 0xFF404040, false);

        // Workpiece Temperature badge right of Temper button (x=92, y=103)
        ItemStack primary = this.menu.getPrimary();
        if (!primary.isEmpty() && !this.menu.hasCrucible()) {
            int wpK = this.menu.workpieceTempK();
            g.text(this.font, Component.translatable("gui.earth_forging.hearth.wp_temp", wpK),
                    92, 103, cls.isSweetSpot(wpK) ? 0xFF8C4A00 : 0xFF404040, false);
        } else if (this.menu.hasCrucible()) {
            g.text(this.font, Component.translatable("gui.earth_forging.hearth.crucible_ready"),
                    92, 103, 0xFF555555, false);
        } else {
            g.text(this.font, Component.translatable("gui.earth_forging.hearth.grate_empty"),
                    92, 103, 0xFF666666, false);
        }

        // Guidance strip text (y=118)
        GuidanceBanner banner = computeGuidanceBanner();
        String clippedGuide = this.font.plainSubstrByWidth(banner.text.getString(), 150);
        g.text(this.font, clippedGuide, 13, 118, 0xFFFFFFFF, false);

        g.text(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFF404040, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (this.showCheatSheet) {
            renderMetallurgyCheatSheet(g);
            return;
        }

        // Hover tooltip over Temperature Gauge
        int tbX = this.leftPos + 12;
        int tbY = this.topPos + 86;
        if (mouseX >= tbX && mouseX <= tbX + 152 && mouseY >= tbY && mouseY <= tbY + 10) {
            ForgingMetallurgy.AlloyClass cls = this.menu.previewAlloyClass();
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("tooltip.earth_forging.alloy_phase",
                    Component.translatable(cls.translationKey())).withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("tooltip.earth_forging.alloy_window",
                    cls.minForgeTempK(), cls.sweetMinK(), cls.sweetMaxK()).withStyle(ChatFormatting.YELLOW));
            lines.add(Component.translatable("gui.earth_forging.hearth.temper_band_tip").withStyle(ChatFormatting.AQUA));
            g.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
            return;
        }

        // Helpful slot hints when hovering empty slots
        if (this.hoveredSlot != null && !this.hoveredSlot.hasItem()) {
            int idx = this.hoveredSlot.index;
            if (idx == 0) {
                g.setComponentTooltipForNextFrame(this.font,
                        List.of(Component.translatable("gui.earth_forging.hearth.slot_grate_tip").withStyle(ChatFormatting.GOLD)),
                        mouseX, mouseY);
            } else if (idx == 1) {
                g.setComponentTooltipForNextFrame(this.font,
                        List.of(Component.translatable("gui.earth_forging.hearth.slot_fuel_tip").withStyle(ChatFormatting.YELLOW)),
                        mouseX, mouseY);
            } else if (idx >= 2 && idx <= 7) {
                g.setComponentTooltipForNextFrame(this.font,
                        List.of(Component.translatable("gui.earth_forging.hearth.slot_crucible_tip").withStyle(ChatFormatting.AQUA)),
                        mouseX, mouseY);
            }
        }
    }

    private record GuidanceBanner(int bgColor, Component text) {}

    private GuidanceBanner computeGuidanceBanner() {
        int heat = this.menu.heatLevel();
        ItemStack primary = this.menu.getPrimary();
        if (heat <= 0) {
            return new GuidanceBanner(0xFF8C2D19, Component.translatable("gui.earth_forging.hearth.guide_need_fuel"));
        }
        if (this.menu.isSmeltActive()) {
            return new GuidanceBanner(0xFF9C5B00, Component.translatable("gui.earth_forging.hearth.guide_smelting", this.menu.smeltPercent()));
        }
        if (this.menu.hasCrucible()) {
            if (this.menu.chargeCount() <= 0) {
                return new GuidanceBanner(0xFF37474F, Component.translatable("gui.earth_forging.hearth.guide_add_charges"));
            }
            if (heat < 2) {
                return new GuidanceBanner(0xFF8C2D19, Component.translatable("gui.earth_forging.hearth.guide_need_lv2"));
            }
            if (this.menu.needsWhiteHeat()) {
                return new GuidanceBanner(0xFF8C2D19, Component.translatable("gui.earth_forging.hearth.guide_need_lv3"));
            }
            return new GuidanceBanner(0xFF2D6A35, Component.translatable("gui.earth_forging.hearth.guide_click_smelt"));
        }
        if (primary.isEmpty()) {
            return new GuidanceBanner(0xFF37474F, Component.translatable("gui.earth_forging.hearth.guide_place_item"));
        }
        if (this.menu.isTemperMode()) {
            int wpK = this.menu.workpieceTempK();
            if (wpK >= 450 && wpK <= 660) {
                return new GuidanceBanner(0xFF1F6E8C, Component.translatable("gui.earth_forging.hearth.guide_temper_ok"));
            }
            return new GuidanceBanner(0xFF1F6E8C, Component.translatable("gui.earth_forging.hearth.guide_temper_lock",
                    ForgingBlockEntities.ForgeHearthBlockEntity.TEMPER_CAP_K));
        }
        ForgingMetallurgy.AlloyClass cls = this.menu.previewAlloyClass();
        int wpK = this.menu.workpieceTempK();
        if (cls.isSweetSpot(wpK)) {
            return new GuidanceBanner(0xFF2D6A35, Component.translatable("gui.earth_forging.hearth.guide_ready_anvil"));
        }
        return new GuidanceBanner(0xFF5A4524, Component.translatable("gui.earth_forging.hearth.guide_heating", cls.sweetMinK()));
    }

    private void renderMetallurgyCheatSheet(GuiGraphicsExtractor g) {
        int px = this.leftPos + this.imageWidth + 4;
        int panelW = 164;
        if (px + panelW > this.width - 4) {
            px = Math.max(4, this.leftPos - panelW - 4);
        }
        int py = this.topPos + 2;
        int panelH = 178;
        g.fill(px - 1, py - 1, px + panelW + 1, py + panelH + 1, 0xFF8B6F47);
        g.fill(px, py, px + panelW, py + panelH, 0xEE181A1E);
        g.fill(px, py, px + panelW, py + 14, 0xFF2B2218);

        int ty = py + 3;
        g.text(this.font, Component.translatable("gui.earth_forging.hearth.sheet.title"), px + 5, ty, 0xFFFFD866, false);
        ty += 15;
        g.text(this.font, Component.translatable("gui.earth_forging.hearth.sheet.alloys"), px + 5, ty, 0xFF9BE7FF, false);
        ty += 11;
        String[] alloyKeys = {
                "gui.earth_forging.hearth.sheet.a1",
                "gui.earth_forging.hearth.sheet.a2",
                "gui.earth_forging.hearth.sheet.a3",
                "gui.earth_forging.hearth.sheet.a4",
                "gui.earth_forging.hearth.sheet.a5",
                "gui.earth_forging.hearth.sheet.a6"
        };
        for (String k : alloyKeys) {
            String s = this.font.plainSubstrByWidth(Component.translatable(k).getString(), panelW - 10);
            g.text(this.font, s, px + 5, ty, 0xFFE6E6E6, false);
            ty += 10;
        }
        ty += 4;
        g.text(this.font, Component.translatable("gui.earth_forging.hearth.sheet.quench"), px + 5, ty, 0xFF7CE8A0, false);
        ty += 11;
        String[] quenchKeys = {
                "gui.earth_forging.hearth.sheet.q1",
                "gui.earth_forging.hearth.sheet.q2",
                "gui.earth_forging.hearth.sheet.q3",
                "gui.earth_forging.hearth.sheet.q4"
        };
        for (String k : quenchKeys) {
            String s = this.font.plainSubstrByWidth(Component.translatable(k).getString(), panelW - 10);
            g.text(this.font, s, px + 5, ty, 0xFFE6E6E6, false);
            ty += 10;
        }
        ty += 4;
        String tip = this.font.plainSubstrByWidth(Component.translatable("gui.earth_forging.hearth.sheet.bellows").getString(), panelW - 10);
        g.text(this.font, tip, px + 5, ty, 0xFFFFC15E, false);
    }

    private static int mapRange(int value, int min, int max, int width) {
        if (value <= min) return 0;
        if (value >= max) return width;
        return Math.round(((value - min) / (float) (max - min)) * width);
    }
}
